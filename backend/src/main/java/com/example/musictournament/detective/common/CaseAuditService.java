package com.example.musictournament.detective.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class CaseAuditService {

    private final CaseAuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public CaseAuditService(CaseAuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void record(Long caseId, Long versionId, String action, String targetResource, Map<String, Object> details, boolean sealedAccess) {
        CaseAuditLog log = new CaseAuditLog();
        log.setCaseId(caseId);
        log.setVersionId(versionId);
        log.setAction(action);
        log.setTargetResource(targetResource);
        log.setSealedAccess(sealedAccess);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof DetectivePrincipal principal) {
            log.setActor(principal.username());
            log.setActorRole(principal.role().name());
        } else if (auth != null && auth.isAuthenticated()) {
            log.setActor(auth.getName());
            log.setActorRole(auth.getAuthorities().stream()
                    .map(a -> a.getAuthority().replace("ROLE_", ""))
                    .findFirst().orElse("SYSTEM"));
        } else {
            log.setActor("SYSTEM");
            log.setActorRole("SYSTEM");
        }

        if (details != null && !details.isEmpty()) {
            try {
                log.setDetailJson(objectMapper.writeValueAsString(details));
            } catch (Exception ex) {
                log.setDetailJson("{\"serializationError\":true}");
            }
        }
        auditLogRepository.save(log);
    }
}

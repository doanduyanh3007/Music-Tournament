package com.example.musictournament.detective.cases;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CaseVersionGuardService {

    private final DetectiveCaseRepository caseRepo;
    private final CaseVersionRepository versionRepo;

    public CaseVersionGuardService(DetectiveCaseRepository caseRepo, CaseVersionRepository versionRepo) {
        this.caseRepo = caseRepo;
        this.versionRepo = versionRepo;
    }

    public record CaseVersionContext(DetectiveCase detectiveCase, CaseVersion version) {}

    public CaseVersionContext requireReadableVersion(Long caseId, Long requestedVersionId) {
        DetectiveCase detectiveCase = caseRepo.findById(caseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy vụ án #" + caseId));
        Long verId = requestedVersionId != null ? requestedVersionId : detectiveCase.getCurrentVersionId();
        if (verId == null) {
            throw new IllegalStateException("Vụ án chưa có phiên bản hiện hành.");
        }
        CaseVersion version = versionRepo.findById(verId)
                .filter(v -> v.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiên bản #" + verId));
        return new CaseVersionContext(detectiveCase, version);
    }

    public CaseVersionContext requireEditableVersion(Long caseId, Long requestedVersionId) {
        CaseVersionContext ctx = requireReadableVersion(caseId, requestedVersionId);
        if (ctx.version().isImmutable() || ctx.version().getStatus() == ProductionStatus.PUBLISHED) {
            throw new IllegalStateException("Phiên bản v" + ctx.version().getVersionNumber()
                    + " đã khóa/phát hành, không thể chỉnh sửa trực tiếp. Hãy tạo phiên bản mới.");
        }
        return ctx;
    }
}

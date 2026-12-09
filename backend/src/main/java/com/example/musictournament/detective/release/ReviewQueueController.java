package com.example.musictournament.detective.release;

import com.example.musictournament.detective.release.ReviewQueueService.ReviewQueueItemDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/detective/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'REVIEWER')")
public class ReviewQueueController {

    private final ReviewQueueService reviewQueueService;

    public ReviewQueueController(ReviewQueueService reviewQueueService) {
        this.reviewQueueService = reviewQueueService;
    }

    public record ReviewActionRequest(String comment) {}
    public record RevisionActionRequest(@NotBlank(message = "Lý do yêu cầu chỉnh sửa không được để trống") String comment) {}

    @GetMapping("/review-queue")
    public List<ReviewQueueItemDto> listQueue() {
        return reviewQueueService.listReviewQueue();
    }

    @PostMapping("/cases/{id}/submit-review")
    @PreAuthorize("hasRole('ADMIN')")
    public ReviewQueueItemDto submitForReview(
            @PathVariable Long id,
            @RequestParam(required = false) Long versionId
    ) {
        return reviewQueueService.submitForReview(id, versionId);
    }

    @PostMapping("/cases/{id}/approve")
    public ReviewQueueItemDto approve(
            @PathVariable Long id,
            @RequestBody(required = false) ReviewActionRequest req
    ) {
        return reviewQueueService.approveCase(id, req != null ? req.comment() : null);
    }

    @PostMapping("/cases/{id}/revision")
    public ReviewQueueItemDto requestRevision(
            @PathVariable Long id,
            @Valid @RequestBody RevisionActionRequest req
    ) {
        return reviewQueueService.requestRevision(id, req.comment());
    }

    @PostMapping("/cases/{id}/reject")
    public ReviewQueueItemDto reject(
            @PathVariable Long id,
            @Valid @RequestBody RevisionActionRequest req
    ) {
        return reviewQueueService.rejectCase(id, req.comment());
    }
}

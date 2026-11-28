package com.lifeledger.ownership.web;

import com.lifeledger.ownership.dto.CreateTransferRequest;
import com.lifeledger.ownership.dto.OwnershipHistoryResponse;
import com.lifeledger.ownership.dto.TimelineEvent;
import com.lifeledger.ownership.dto.TransferDirection;
import com.lifeledger.ownership.dto.TransferResponse;
import com.lifeledger.ownership.service.OwnershipHistoryService;
import com.lifeledger.ownership.service.OwnershipTransferService;
import com.lifeledger.ownership.service.TimelineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@Tag(name = "Ownership", description = "Ownership transfers (State pattern), ownership history and product timeline")
@RestController
@RequestMapping("/api/v1")
public class OwnershipController {

    private final OwnershipTransferService transfers;
    private final OwnershipHistoryService history;
    private final TimelineService timeline;

    public OwnershipController(OwnershipTransferService transfers, OwnershipHistoryService history,
                               TimelineService timeline) {
        this.transfers = transfers;
        this.history = history;
        this.timeline = timeline;
    }

    @Operation(summary = "Start a transfer to another user (current owner)")
    @PostMapping("/ownership-transfers")
    public ResponseEntity<TransferResponse> initiate(@Valid @RequestBody CreateTransferRequest request) {
        TransferResponse created = transfers.initiate(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "My transfers", description = "direction=incoming|outgoing; both when omitted")
    @GetMapping("/ownership-transfers")
    public Page<TransferResponse> list(
            @RequestParam(required = false) String direction,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return transfers.list(TransferDirection.parse(direction), pageable);
    }

    @Operation(summary = "One transfer (sender, recipient or ADMIN)")
    @GetMapping("/ownership-transfers/{id}")
    public TransferResponse get(@PathVariable Long id) {
        return transfers.get(id);
    }

    @Operation(summary = "Accept a pending transfer (recipient)")
    @PostMapping("/ownership-transfers/{id}/accept")
    public TransferResponse accept(@PathVariable Long id) {
        return transfers.accept(id);
    }

    @Operation(summary = "Reject a pending transfer (recipient)")
    @PostMapping("/ownership-transfers/{id}/reject")
    public TransferResponse reject(@PathVariable Long id) {
        return transfers.reject(id);
    }

    @Operation(summary = "Cancel a pending or accepted transfer (sender)")
    @PostMapping("/ownership-transfers/{id}/cancel")
    public TransferResponse cancel(@PathVariable Long id) {
        return transfers.cancel(id);
    }

    @Operation(summary = "Complete an accepted transfer (sender)",
            description = "Changes the owner, closes/opens ownership history, revokes access grants "
                    + "and gives the recipient SELLER, all in one transaction")
    @PostMapping("/ownership-transfers/{id}/complete")
    public TransferResponse complete(@PathVariable Long id) {
        return transfers.complete(id);
    }

    @Operation(summary = "Ownership history of a product (owner, share holder, ADMIN)")
    @GetMapping("/products/{id}/ownership-history")
    public List<OwnershipHistoryResponse> ownershipHistory(@PathVariable Long id) {
        return history.historyFor(id);
    }

    @Operation(summary = "Timeline of a product: service, ownership and warranty events, newest first")
    @GetMapping("/products/{id}/timeline")
    public List<TimelineEvent> timeline(@PathVariable Long id) {
        return timeline.timeline(id);
    }
}

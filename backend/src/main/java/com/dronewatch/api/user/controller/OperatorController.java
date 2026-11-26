package com.dronewatch.api.user.controller;

import com.dronewatch.api.user.dto.AssignOperatorFleetsRequest;
import com.dronewatch.api.user.dto.CreateOperatorRequest;
import com.dronewatch.api.user.dto.OperatorResponse;
import com.dronewatch.api.user.service.OperatorManagementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/operators")
@RequiredArgsConstructor
@Tag(name = "Operators")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasRole('ADMIN')")
public class OperatorController {
    private final OperatorManagementService operatorManagementService;

    @GetMapping
    @Operation(summary = "List operator accounts")
    public List<OperatorResponse> listOperators() {
        return operatorManagementService.listOperators();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an operator and optionally assign fleets")
    public OperatorResponse createOperator(@Valid @RequestBody CreateOperatorRequest request) {
        return operatorManagementService.createOperator(request);
    }

    @PutMapping("/{operatorId}/fleets")
    @Operation(summary = "Replace an operator's fleet assignments")
    public OperatorResponse assignFleets(@PathVariable UUID operatorId,
                                         @Valid @RequestBody AssignOperatorFleetsRequest request) {
        return operatorManagementService.assignFleets(operatorId, request);
    }
}

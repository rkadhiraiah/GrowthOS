package com.growthos.tenant.internal;

import com.growthos.tenant.api.BranchLookupService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
class DefaultBranchLookupService implements BranchLookupService {

    private final BranchRepository branchRepository;

    DefaultBranchLookupService(BranchRepository branchRepository) {
        this.branchRepository = branchRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BranchInfo> findBranch(UUID tenantId, UUID branchId) {
        return branchRepository.findById(branchId)
                .filter(b -> b.getTenantId().equals(tenantId))
                .map(this::toInfo);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BranchInfo> listBranches(UUID tenantId) {
        return branchRepository.findByTenantIdOrderByCreatedAtAsc(tenantId).stream()
                .map(this::toInfo)
                .toList();
    }

    private BranchInfo toInfo(BranchEntity b) {
        return new BranchInfo(b.getId(), b.getTenantId(), b.getName(), b.getCode(), b.getTimezone(), b.isActive());
    }
}

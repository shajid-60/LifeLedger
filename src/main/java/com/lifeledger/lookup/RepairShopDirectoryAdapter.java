package com.lifeledger.lookup;

import com.lifeledger.repairshop.RepairShopQueryService;
import com.lifeledger.repairshop.domain.RepairShop;
import com.lifeledger.repairshop.repository.RepairShopRepository;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** {@link RepairShopDirectory} backed by M1's {@link RepairShopQueryService}. */
@Component
class RepairShopDirectoryAdapter implements RepairShopDirectory {

    private final RepairShopQueryService shops;
    private final RepairShopRepository repository;

    RepairShopDirectoryAdapter(RepairShopQueryService shops, RepairShopRepository repository) {
        this.shops = shops;
        this.repository = repository;
    }

    @Override
    public Optional<Long> findApprovedShopIdByManager(Long userId) {
        return shops.findApprovedShopIdByManager(userId);
    }

    @Override
    public Map<Long, String> findNames(Collection<Long> shopIds) {
        if (shopIds.isEmpty()) {
            return Map.of();
        }
        return repository.findAllById(shopIds).stream()
                .collect(Collectors.toMap(RepairShop::getId, RepairShop::getName));
    }
}

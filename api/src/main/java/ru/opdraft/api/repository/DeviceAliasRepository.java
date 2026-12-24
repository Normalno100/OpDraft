package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.opdraft.api.entity.DeviceAlias;

import java.util.List;
import java.util.Optional;

public interface DeviceAliasRepository extends JpaRepository<DeviceAlias, Long> {

    List<DeviceAlias> findByDeviceId(Long deviceId);

    List<DeviceAlias> findByDeviceBaySubstationId(Long substationId);

    List<DeviceAlias> findByAliasIgnoreCase(String alias);

    List<DeviceAlias> findByNormalizedAlias(String normalizedAlias);

    Optional<DeviceAlias> findFirstByDeviceIdAndAlias(Long deviceId, String alias);
}

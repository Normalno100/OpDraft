package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.opdraft.api.entity.BlockingRuleEntity;

import java.util.List;

public interface BlockingRuleRepository extends JpaRepository<BlockingRuleEntity, Long> {

    List<BlockingRuleEntity> findByEnabledTrueOrderByCodeAsc();
}

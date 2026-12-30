package ru.opdraft.api.service;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import ru.opdraft.api.dto.BayDto;
import ru.opdraft.api.dto.BayRequest;
import ru.opdraft.api.entity.Bay;
import ru.opdraft.api.entity.Substation;
import ru.opdraft.api.exception.ResourceNotFoundException;
import ru.opdraft.api.repository.BayRepository;
import ru.opdraft.api.repository.SubstationRepository;
import ru.opdraft.api.security.CurrentActor;

import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class BayService {

    private final BayRepository bayRepository;
    private final SubstationRepository substationRepository;
    private final AuditPublisher auditPublisher;

    public BayService(BayRepository bayRepository, SubstationRepository substationRepository,
                      AuditPublisher auditPublisher) {
        this.bayRepository = bayRepository;
        this.substationRepository = substationRepository;
        this.auditPublisher = auditPublisher;
    }

    public Page<BayDto> findAll(int page, int size, Long substationId, String name) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "name"));
        Specification<Bay> spec = (root, query, cb) -> cb.conjunction();
        if (substationId != null) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get("substation").get("id"), substationId));
        }
        if (StringUtils.hasText(name)) {
            String pattern = "%" + name.trim().toLowerCase(Locale.ROOT) + "%";
            spec = spec.and((root, query, cb) ->
                    cb.like(cb.lower(root.<String>get("name")), pattern));
        }
        return bayRepository.findAll(spec, pageable).map(BayService::toDto);
    }

    @Transactional
    @CacheEvict(cacheNames = NetworkModelService.CACHE, allEntries = true)
    public BayDto create(BayRequest request) {
        Substation substation = substationRepository.findById(request.substationId())
                .orElseThrow(() -> new ResourceNotFoundException("Substation", request.substationId()));
        Bay bay = new Bay(substation, request.name(), request.voltageKv());
        bay.setCreatedBy(CurrentActor.name());
        BayDto after = toDto(bayRepository.save(bay));
        auditPublisher.publish("BAY_CREATED", "BAY", after.id(), null, after);
        return after;
    }

    @Transactional
    @CacheEvict(cacheNames = NetworkModelService.CACHE, allEntries = true)
    public BayDto update(Long id, BayRequest request) {
        Bay bay = bayRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Bay", id));
        BayDto before = toDto(bay);
        Substation substation = substationRepository.findById(request.substationId())
                .orElseThrow(() -> new ResourceNotFoundException("Substation", request.substationId()));
        bay.setSubstation(substation);
        bay.setName(request.name());
        bay.setVoltageKv(request.voltageKv());
        BayDto after = toDto(bayRepository.save(bay));
        auditPublisher.publish("BAY_UPDATED", "BAY", id, before, after);
        return after;
    }

    private static BayDto toDto(Bay bay) {
        return new BayDto(
                bay.getId(),
                bay.getSubstation().getId(),
                bay.getName(),
                bay.getVoltageKv());
    }
}

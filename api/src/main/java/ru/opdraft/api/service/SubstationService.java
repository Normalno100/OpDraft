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
import ru.opdraft.api.dto.SubstationDto;
import ru.opdraft.api.dto.SubstationRequest;
import ru.opdraft.api.entity.Substation;
import ru.opdraft.api.exception.ResourceNotFoundException;
import ru.opdraft.api.repository.SubstationRepository;
import ru.opdraft.api.security.CurrentActor;

import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class SubstationService {

    private final SubstationRepository repository;
    private final AuditPublisher auditPublisher;

    public SubstationService(SubstationRepository repository, AuditPublisher auditPublisher) {
        this.repository = repository;
        this.auditPublisher = auditPublisher;
    }

    public Page<SubstationDto> findAll(int page, int size, String name) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "name"));
        Specification<Substation> spec = (root, query, cb) -> cb.conjunction();
        if (StringUtils.hasText(name)) {
            String pattern = "%" + name.trim().toLowerCase(Locale.ROOT) + "%";
            spec = spec.and((root, query, cb) ->
                    cb.like(cb.lower(root.<String>get("name")), pattern));
        }
        return repository.findAll(spec, pageable).map(SubstationService::toDto);
    }

    @Transactional
    @CacheEvict(cacheNames = NetworkModelService.CACHE, allEntries = true)
    public SubstationDto create(SubstationRequest request) {
        Substation substation = new Substation(request.name(), request.voltageKv(), request.description());
        substation.setCreatedBy(CurrentActor.name());
        SubstationDto after = toDto(repository.save(substation));
        auditPublisher.publish("SUBSTATION_CREATED", "SUBSTATION", after.id(), null, after);
        return after;
    }

    @Transactional
    @CacheEvict(cacheNames = NetworkModelService.CACHE, allEntries = true)
    public SubstationDto update(Long id, SubstationRequest request) {
        Substation substation = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Substation", id));
        SubstationDto before = toDto(substation);
        substation.setName(request.name());
        substation.setVoltageKv(request.voltageKv());
        substation.setDescription(request.description());
        SubstationDto after = toDto(repository.save(substation));
        auditPublisher.publish("SUBSTATION_UPDATED", "SUBSTATION", id, before, after);
        return after;
    }

    private static SubstationDto toDto(Substation substation) {
        return new SubstationDto(
                substation.getId(),
                substation.getName(),
                substation.getVoltageKv(),
                substation.getDescription());
    }
}

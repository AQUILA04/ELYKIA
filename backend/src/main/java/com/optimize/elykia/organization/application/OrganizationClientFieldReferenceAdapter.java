package com.optimize.elykia.organization.application;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.client.api.ClientFieldReferencePort;
import com.optimize.elykia.organization.infrastructure.persistence.LocalityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
public class OrganizationClientFieldReferenceAdapter implements ClientFieldReferencePort {

    private final LocalityRepository localityRepository;

    @Override
    public boolean localityExists(String name) {
        if (!StringUtils.hasText(name)) {
            return false;
        }
        return localityRepository.findFirstByNameIgnoreCaseAndStateNot(name.trim(), State.DELETED).isPresent();
    }
}

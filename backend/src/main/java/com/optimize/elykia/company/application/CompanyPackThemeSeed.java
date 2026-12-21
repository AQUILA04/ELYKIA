package com.optimize.elykia.company.application;

import com.optimize.common.securities.config.ClusterInitLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;

/**
 * Applies company-pack colors on first start when the singleton profile still
 * uses the unmodified ELYKIA palette.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CompanyPackThemeSeed implements ApplicationListener<ApplicationReadyEvent> {

    private final ClusterInitLock clusterInitLock;
    private final CompanyProfileService companyProfileService;

    @Override
    public void onApplicationEvent(@NonNull ApplicationReadyEvent event) {
        clusterInitLock.run(() -> {
            boolean applied = companyProfileService.applyPackColorsIfUnmodified();
            if (applied) {
                log.info("Company pack colors applied to unmodified ELYKIA palette");
            }
        });
    }
}

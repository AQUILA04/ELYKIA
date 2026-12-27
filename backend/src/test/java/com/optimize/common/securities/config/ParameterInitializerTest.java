package com.optimize.common.securities.config;

import com.optimize.common.securities.repository.ParameterRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParameterInitializerTest {

    @Mock
    private ClusterInitLock clusterInitLock;

    @Mock
    private ParameterRepository parameterRepository;

    @Test
    void initDoesNotAcquireClusterLockWhenDisabled() {
        ParameterProperties props = new ParameterProperties();
        props.setInitEnabled(false);

        ParameterInitializer initializer = new ParameterInitializer(clusterInitLock, parameterRepository, props);
        initializer.init();

        verifyNoInteractions(clusterInitLock, parameterRepository);
    }

    @Test
    void initAcquiresClusterLockAndCreatesMissingParametersWhenEnabled() {
        ParameterProperties props = new ParameterProperties();
        props.setInitEnabled(true);
        ParameterProperties.ParameterData item = new ParameterProperties.ParameterData();
        item.setKey("TEST_KEY");
        item.setValue("true");
        item.setDescription("desc");
        props.setInitData(List.of(item));

        doAnswer(invocation -> {
            invocation.<Runnable>getArgument(0).run();
            return null;
        }).when(clusterInitLock).run(any(Runnable.class));
        when(parameterRepository.findByKey("TEST_KEY")).thenReturn(Optional.empty());

        ParameterInitializer initializer = new ParameterInitializer(clusterInitLock, parameterRepository, props);
        initializer.init();

        verify(clusterInitLock).run(any(Runnable.class));
        verify(parameterRepository).save(any());
        verify(parameterRepository, never()).delete(any());
    }
}

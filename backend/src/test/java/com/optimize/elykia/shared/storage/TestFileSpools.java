package com.optimize.elykia.shared.storage;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

public final class TestFileSpools {

    private TestFileSpools() {
    }

    public static FileSpool inMemory() {
        Map<String, SpooledFile> rows = new HashMap<>();
        SpooledFileRepository repository = mock(SpooledFileRepository.class);
        lenient().when(repository.save(any())).thenAnswer(invocation -> {
            SpooledFile file = invocation.getArgument(0);
            rows.put(file.getRef(), file);
            return file;
        });
        lenient().when(repository.findById(any()))
                .thenAnswer(invocation -> Optional.ofNullable(rows.get(invocation.<String>getArgument(0))));
        lenient().doAnswer(invocation -> rows.remove(invocation.<SpooledFile>getArgument(0).getRef()))
                .when(repository).delete(any());
        return new FileSpool(repository, Clock.systemUTC());
    }
}

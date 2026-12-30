package com.biolog.biologserver.observation.local;

import com.biolog.biologserver.observation.domain.Observation;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.TransactionStatus;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class LocalDummyObservationSeederTests {
    @Test
    void insertsOnlyMissingObservations() {
        LocalDummyObservationStore store = mock(LocalDummyObservationStore.class);
        when(store.isPostgreSql()).thenReturn(true);
        when(store.findOrCreateDummyUserId()).thenReturn(7);
        when(store.findState(7)).thenReturn(
                new LocalDummyObservationStore.DummyObservationState(80, 120),
                new LocalDummyObservationStore.DummyObservationState(100, 140)
        );
        when(store.insertObservations(7, 121, 140)).thenReturn(20);
        LocalDummyObservationSeeder seeder = seeder(store, 100);

        seeder.run(mock(ApplicationArguments.class));

        verify(store).acquireTransactionLock();
        verify(store).insertObservations(7, 121, 140);
        verify(store, never()).deleteHighestSequenceObservations(any(Integer.class), any(Long.class));
        verify(store).analyzeObservations();
    }

    @Test
    void deletesOnlyExcessDummyObservations() {
        LocalDummyObservationStore store = mock(LocalDummyObservationStore.class);
        when(store.isPostgreSql()).thenReturn(true);
        when(store.findOrCreateDummyUserId()).thenReturn(7);
        when(store.findState(7)).thenReturn(
                new LocalDummyObservationStore.DummyObservationState(130, 150),
                new LocalDummyObservationStore.DummyObservationState(100, 120)
        );
        when(store.deleteHighestSequenceObservations(7, 30)).thenReturn(30);
        LocalDummyObservationSeeder seeder = seeder(store, 100);

        seeder.run(mock(ApplicationArguments.class));

        verify(store).deleteHighestSequenceObservations(7, 30);
        verify(store, never()).insertObservations(any(Integer.class), any(Long.class), any(Long.class));
        verify(store).analyzeObservations();
    }

    @Test
    void performsNoWritesWhenTargetAlreadyMatches() {
        LocalDummyObservationStore store = mock(LocalDummyObservationStore.class);
        when(store.isPostgreSql()).thenReturn(true);
        when(store.findOrCreateDummyUserId()).thenReturn(7);
        when(store.findState(7)).thenReturn(
                new LocalDummyObservationStore.DummyObservationState(100, 100),
                new LocalDummyObservationStore.DummyObservationState(100, 100)
        );
        LocalDummyObservationSeeder seeder = seeder(store, 100);

        seeder.run(mock(ApplicationArguments.class));

        verify(store, never()).insertObservations(any(Integer.class), any(Long.class), any(Long.class));
        verify(store, never()).deleteHighestSequenceObservations(any(Integer.class), any(Long.class));
        verify(store, never()).analyzeObservations();
    }

    @Test
    void skipsPostgresSpecificWorkForH2Tests() {
        LocalDummyObservationStore store = mock(LocalDummyObservationStore.class);
        when(store.isPostgreSql()).thenReturn(false);
        LocalDummyObservationSeeder seeder = seeder(store, 100);

        seeder.run(mock(ApplicationArguments.class));

        verify(store).isPostgreSql();
        verifyNoMoreInteractions(store);
    }

    @Test
    void rejectsObservationCountsOutsideSupportedRange() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            assertFalse(factory.getValidator()
                    .validate(new LocalDummyObservationProperties(0))
                    .isEmpty());
            assertFalse(factory.getValidator()
                    .validate(new LocalDummyObservationProperties(5_000_001))
                    .isEmpty());
        }
    }

    private static LocalDummyObservationSeeder seeder(
            LocalDummyObservationStore store,
            int targetCount
    ) {
        TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            org.springframework.transaction.support.TransactionCallback<?> callback =
                    invocation.getArgument(0);
            return callback.doInTransaction(mock(TransactionStatus.class));
        });
        return new LocalDummyObservationSeeder(
                store,
                new LocalDummyObservationProperties(targetCount),
                transactionTemplate
        );
    }
}

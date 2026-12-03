package com.kdmm.secretsanta.service;

import com.kdmm.secretsanta.repository.ParticipantRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParticipantRetentionServiceTest {

    @Mock
    private ParticipantRepository participantRepository;

    @Test
    @DisplayName("cleanup borra solo lo no confirmado caducado hace más de 7 días")
    void cleanupUsesTheConfiguredCutoff() {
        when(participantRepository.deleteUnconfirmedExpiredBefore(any())).thenReturn(3);

        ParticipantRetentionService service = new ParticipantRetentionService(participantRepository, 7);
        int deleted = service.cleanup();

        assertEquals(3, deleted);
        ArgumentCaptor<LocalDateTime> cutoff = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(participantRepository).deleteUnconfirmedExpiredBefore(cutoff.capture());

        LocalDateTime expected = LocalDateTime.now().minusDays(7);
        assertTrue(cutoff.getValue().isAfter(expected.minusMinutes(1)));
        assertTrue(cutoff.getValue().isBefore(expected.plusMinutes(1)));
    }

    @Test
    @DisplayName("un valor no positivo se limita a un día")
    void cleanupClampsNonPositiveRetention() {
        when(participantRepository.deleteUnconfirmedExpiredBefore(any())).thenReturn(0);

        ParticipantRetentionService service = new ParticipantRetentionService(participantRepository, 0);
        service.cleanup();

        ArgumentCaptor<LocalDateTime> cutoff = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(participantRepository).deleteUnconfirmedExpiredBefore(cutoff.capture());

        LocalDateTime expected = LocalDateTime.now().minusDays(1);
        assertTrue(cutoff.getValue().isAfter(expected.minusMinutes(1)));
        assertTrue(cutoff.getValue().isBefore(expected.plusMinutes(1)));
    }
}

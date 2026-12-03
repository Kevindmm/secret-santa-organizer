package com.kdmm.secretsanta.service;

import com.kdmm.secretsanta.repository.ParticipantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Applies the retention promise shown on the privacy page: an address that
 * never confirmed is removed once its confirmation link has been expired for
 * the configured number of days. Confirmed rows are never touched here.
 */
@Service
public class ParticipantRetentionService {

    private static final Logger log = LoggerFactory.getLogger(ParticipantRetentionService.class);

    private final ParticipantRepository participantRepository;
    private final int retentionDays;

    public ParticipantRetentionService(
            ParticipantRepository participantRepository,
            @Value("${app.retention.unconfirmed-days:7}") int retentionDays) {
        this.participantRepository = participantRepository;
        this.retentionDays = Math.max(1, retentionDays);
    }

    @Scheduled(cron = "${app.retention.cron:0 30 3 * * *}")
    @Transactional
    public void deleteExpiredUnconfirmedParticipants() {
        int deleted = cleanup();
        if (deleted > 0) {
            log.info("Retention cleanup removed {} unconfirmed participants", deleted);
        }
    }

    int cleanup() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(retentionDays);
        return participantRepository.deleteUnconfirmedExpiredBefore(cutoff);
    }
}

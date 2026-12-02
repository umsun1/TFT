package com.tft.batch.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;

import com.tft.batch.client.RiotLeagueClient;
import com.tft.batch.client.RiotMatchClient;
import com.tft.batch.client.RiotSummonerClient;
import com.tft.batch.client.dto.RiotMatchDetailResponse;
import com.tft.batch.ratelimit.RiotRateLimitedException;
import com.tft.batch.ratelimit.RiotRateLimiter;
import com.tft.batch.repository.GameInfoRepository;
import com.tft.batch.repository.LpHistoryRepository;

/** 수집 작업 하나를 처리할 때 오류 종류별로 작업이 어디로 가는지 검증한다. */
class MatchFetchServiceTest {

    private RedisQueueService queue;
    private RiotMatchClient matchClient;
    private MatchDetailSaveService saveService;
    private RiotRateLimiter rateLimiter;
    private MatchFetchService service;

    @BeforeEach
    void setUp() {
        queue = mock(RedisQueueService.class);
        matchClient = mock(RiotMatchClient.class);
        saveService = mock(MatchDetailSaveService.class);
        rateLimiter = mock(RiotRateLimiter.class);
        service = new MatchFetchService(queue, matchClient, mock(RiotSummonerClient.class), saveService,
                mock(GameInfoRepository.class), rateLimiter, mock(RiotLeagueClient.class),
                mock(LpHistoryRepository.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "seasonStart", "2026-12-02T06:00:00");
        org.springframework.test.util.ReflectionTestUtils.setField(service, "setNumber", 19);
        when(queue.popTask()).thenReturn(new RedisQueueService.QueueTask("KR_1", "MATCH", 99));
    }

    @Test
    void savesMatchAndClearsRetryCountOnSuccess() throws Exception {
        RiotMatchDetailResponse response = matchOfSet(19);
        when(matchClient.fetchMatchDetail("KR_1")).thenReturn(response);

        service.fetchNext();

        verify(saveService).save(response);
        verify(queue).pushDiscoveredSummoner("p1");
        verify(queue).pushDiscoveredSummoner("p2");
        verify(queue).clearRetry(any());
        verify(queue, never()).pushTask(anyString(), anyString(), anyDouble());
    }

    @Test
    void skipsMatchOfAnotherSet() throws Exception {
        RiotMatchDetailResponse lastSeason = matchOfSet(18);
        when(matchClient.fetchMatchDetail("KR_1")).thenReturn(lastSeason);

        service.fetchNext();

        verify(saveService, never()).save(any());
        verify(queue, never()).pushDiscoveredSummoner(anyString());
    }

    @Test
    void periodicMatchesGoBeforeSummonersButSearchedMatchesGoAfter() {
        when(matchClient.fetchMatchIds(anyString(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt(), any())).thenReturn(java.util.List.of("KR_9"));

        when(queue.popTask()).thenReturn(new RedisQueueService.QueueTask("p1", "SUMMONER", 10));
        service.fetchNext();
        verify(queue).pushTask("KR_9", "MATCH", 11);

        when(queue.popTask()).thenReturn(new RedisQueueService.QueueTask("p1", "SUMMONER", 999));
        service.fetchNext();
        verify(queue).pushTask("KR_9", "MATCH", 998);
    }

    private static RiotMatchDetailResponse matchOfSet(int set) throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper().readValue(
                "{\"metadata\":{\"participants\":[\"p1\",\"p2\"]},\"info\":{\"tft_set_number\":" + set + "}}",
                RiotMatchDetailResponse.class);
    }

    @Test
    void doesNotTakeTaskWhileRateLimitBudgetIsExhausted() {
        when(rateLimiter.peekWaitMillis()).thenReturn(5_000L);

        service.fetchNext();

        verify(queue, never()).popTask();
    }

    @Test
    void requeuesWithSamePriorityOn429WithoutCountingAsFailure() {
        when(matchClient.fetchMatchDetail("KR_1")).thenThrow(
                HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "", new HttpHeaders(), null, null));

        service.fetchNext();

        verify(queue).pushTask("KR_1", "MATCH", 99);
        verify(queue, never()).incrementRetry(any());
    }

    @Test
    void requeuesWhenBudgetRunsOutInTheMiddleOfTask() {
        when(matchClient.fetchMatchDetail("KR_1")).thenThrow(new RiotRateLimitedException(1_000));

        service.fetchNext();

        verify(queue).pushTask("KR_1", "MATCH", 99);
        verify(queue, never()).incrementRetry(any());
    }

    @Test
    void retriesTransientErrorWhileUnderLimit() {
        when(matchClient.fetchMatchDetail("KR_1")).thenThrow(
                HttpServerErrorException.create(HttpStatus.SERVICE_UNAVAILABLE, "", new HttpHeaders(), null, null));
        when(queue.incrementRetry(any())).thenReturn(1L);

        service.fetchNext();

        verify(queue).pushTask("KR_1", "MATCH", 99);
        verify(queue, never()).markFailed(any(), anyString());
    }

    @Test
    void movesTaskToFailedListAfterMaxRetries() {
        when(matchClient.fetchMatchDetail("KR_1")).thenThrow(new RuntimeException("connection reset"));
        when(queue.incrementRetry(any())).thenReturn((long) MatchFetchService.MAX_RETRIES + 1);

        service.fetchNext();

        verify(queue, never()).pushTask(anyString(), anyString(), anyDouble());
        verify(queue).markFailed(any(), anyString());
    }

    @Test
    void doesNotRetryNotFound() {
        when(matchClient.fetchMatchDetail("KR_1")).thenThrow(
                HttpClientErrorException.create(HttpStatus.NOT_FOUND, "", new HttpHeaders(), null, null));

        service.fetchNext();

        verify(queue, never()).pushTask(anyString(), anyString(), anyDouble());
        verify(queue, never()).incrementRetry(any());
        verify(queue).markFailed(any(), anyString());
    }
}

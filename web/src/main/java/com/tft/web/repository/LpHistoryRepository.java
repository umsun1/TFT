package com.tft.web.repository;

import com.tft.web.domain.LpHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface LpHistoryRepository extends JpaRepository<LpHistory, Long> {
    List<LpHistory> findTop15ByPuuidAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(String puuid, java.time.LocalDateTime seasonStart);
    
    // 가장 최근 기록 하나 가져오기
    LpHistory findTopByPuuidOrderByCreatedAtDesc(String puuid);

    @Query(value = """
        SELECT *
        FROM (
            SELECT *, ROW_NUMBER() OVER (PARTITION BY puuid ORDER BY created_at DESC) as rn
            FROM lp_history
            WHERE created_at >= :seasonStart
        ) t
        WHERE t.rn = 1
        ORDER BY 
            CASE tier
                WHEN 'CHALLENGER' THEN 1
                WHEN 'GRANDMASTER' THEN 2
                WHEN 'MASTER' THEN 3
                WHEN 'DIAMOND' THEN 4
                WHEN 'EMERALD' THEN 5
                WHEN 'PLATINUM' THEN 6
                WHEN 'GOLD' THEN 7
                WHEN 'SILVER' THEN 8
                WHEN 'BRONZE' THEN 9
                WHEN 'IRON' THEN 10
                ELSE 11
            END,
            CASE rank_str
                WHEN 'I' THEN 1
                WHEN 'II' THEN 2
                WHEN 'III' THEN 3
                WHEN 'IV' THEN 4
                ELSE 5
            END,
            lp DESC
        LIMIT 300
        """, nativeQuery = true)
    List<LpHistory> findTopRankers(@org.springframework.data.repository.query.Param("seasonStart") java.time.LocalDateTime seasonStart);
}

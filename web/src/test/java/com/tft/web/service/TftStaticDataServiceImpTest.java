package com.tft.web.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tft.web.model.dto.ChampionDto;

/** 배치툴 챔피언 목록이 CDragon의 현재 세트로만 만들어지는지 검증한다. */
class TftStaticDataServiceImpTest {

    @Test
    void 번호가_가장_큰_세트의_챔피언만_코스트순으로_고르고_소환수는_뺀다() throws Exception {
        JsonNode sets = new ObjectMapper().readTree("""
                {
                  "9":  {"champions": [{"apiName": "OLD_A", "name": "9세트", "cost": 1, "traits": ["옛"]}]},
                  "18": {"champions": [
                    {"apiName": "DA_Five", "name": "5코", "cost": 5, "traits": ["기원자"]},
                    {"apiName": "TFT_Krug", "name": "돌거북", "cost": 1, "traits": []},
                    {"apiName": "TFT_Dummy", "name": "훈련 봇", "cost": 8, "traits": ["x"]},
                    {"apiName": "DA_One", "name": "1코", "cost": 1, "traits": ["협곡야수", "적응가"],
                     "squareIcon": "ASSETS/Characters/TFT18_One/Skins/Base/Images/one_splash_tile.TEX"}
                  ]},
                  "17": {"champions": [{"apiName": "TFT17_A", "name": "17세트", "cost": 2, "traits": ["a"]}]}
                }
                """);

        List<ChampionDto> champions = TftStaticDataServiceImp.currentSetChampions(sets, id -> "img/" + id);

        assertThat(champions).extracting(ChampionDto::getId).containsExactly("DA_One", "DA_Five");
        assertThat(champions.get(0).getTraits()).containsExactly("협곡야수", "적응가");
        // 정사각형 초상화가 있으면 그것을, 없으면 기본 이미지를 쓴다
        assertThat(champions.get(0).getImgUrl()).isEqualTo(
                "https://raw.communitydragon.org/latest/game/assets/characters/tft18_one/skins/base/images/one_splash_tile.png");
        assertThat(champions.get(1).getImgUrl()).isEqualTo("img/DA_Five");
    }

    @Test
    void CDragon이_아직_지난_세트면_DDragon_목록을_쓴다() {
        List<ChampionDto> ddragon = List.of(champion("DA_Gnar19"), champion("DA_Zoe19"));
        List<ChampionDto> oldSet = List.of(champion("DA_18_Xayah"));
        List<ChampionDto> sameSet = List.of(champion("DA_Gnar19"));

        assertThat(TftStaticDataServiceImp.boardChampions(ddragon, oldSet)).isSameAs(ddragon);
        assertThat(TftStaticDataServiceImp.boardChampions(ddragon, sameSet)).isSameAs(sameSet);
        assertThat(TftStaticDataServiceImp.boardChampions(List.of(), oldSet)).isSameAs(oldSet);
    }

    private static ChampionDto champion(String id) {
        return ChampionDto.builder().id(id).build();
    }
}

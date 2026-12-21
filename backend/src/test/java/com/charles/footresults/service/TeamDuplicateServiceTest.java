package com.charles.footresults.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.charles.footresults.domain.Team;
import com.charles.footresults.dto.TeamDuplicateDto;
import com.charles.footresults.dto.TeamPairCount;
import com.charles.footresults.repository.MatchRepository;
import com.charles.footresults.repository.TeamRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

class TeamDuplicateServiceTest {

    private final TeamRepository teamRepository = mock(TeamRepository.class);
    private final MatchRepository matchRepository = mock(MatchRepository.class);
    private final TeamDuplicateService service = new TeamDuplicateService(teamRepository, matchRepository);

    @Test
    void casseAccentsEspacesSiglesEtOrdreDesMots() {
        assertThat(pairs("AS ROME", "Rome")).containsExactly("AS ROME/Rome 100");
        assertThat(pairs("BODÖ GLIMT", "Bodo/Glimt")).containsExactly("BODÖ GLIMT/Bodo/Glimt 100");
        assertThat(pairs("SAINT ETIENNE", "ST ETIENNE")).hasSize(1);
        assertThat(pairs("DINAMO KIEV", "KIEV DINAMO")).containsExactly("DINAMO KIEV/KIEV DINAMO 100");
    }

    @Test
    void lettresInverseesOuNomContenuDansLAutre() {
        assertThat(pairs("VLLAZINA", "VLLAZNIA")).containsExactly("VLLAZINA/VLLAZNIA 88");
        assertThat(pairs("DILA GORI", "GORI")).containsExactly("DILA GORI/GORI 50");
        assertThat(pairs("ATALANTA BERGAME", "ATLANTA")).hasSize(1);
    }

    @Test
    void nomsDifferentsSelectionsEtPlacesADeterminerIgnores() {
        assertThat(pairs("LENS", "MARSEILLE")).isEmpty();
        assertThat(pairs("A DETERMINER (1)", "A DETERMINER (2)")).isEmpty();
        assertThat(pairs("France", "FRANCE FC")).isEmpty();
    }

    @Test
    void homonymesDePaysDifferentsIgnoresSaufPaysInconnu() {
        when(teamRepository.findAll())
                .thenReturn(List.of(
                        team(1L, "RANGERS", "Ecosse"),
                        team(2L, "FC RANGERS", "Andorre"),
                        team(3L, "RANGERS FC", null)));

        assertThat(service.findDuplicates())
                .extracting(p -> p.team1().id() + "-" + p.team2().id())
                .containsExactlyInAnyOrder("1-3", "2-3");
    }

    @Test
    void clubsQuiSeSontAffrontesIgnoresEtMatchsComptes() {
        when(teamRepository.findAll())
                .thenReturn(List.of(
                        team(1L, "SLAVIA PRAGUE", "France"),
                        team(2L, "SPARTA PRAGUE", "France"),
                        team(3L, "SPARTA PRAHA", "France")));
        when(matchRepository.countByPair())
                .thenReturn(List.of(new TeamPairCount(2L, 1L, 2), new TeamPairCount(1L, 3L, 1)));

        List<TeamDuplicateDto> found = service.findDuplicates();

        assertThat(found).hasSize(1);
        assertThat(found.getFirst().team1().id()).isEqualTo(2L);
        assertThat(found.getFirst().matches1()).isEqualTo(2);
        assertThat(found.getFirst().matches2()).isEqualTo(1);
    }

    private List<String> pairs(String name1, String name2) {
        when(teamRepository.findAll()).thenReturn(List.of(team(1L, name1, "France"), team(2L, name2, "France")));
        return service.findDuplicates().stream()
                .map(p -> p.team1().name() + "/" + p.team2().name() + " " + p.similarity())
                .toList();
    }

    private static Team team(Long id, String name, String country) {
        Team team = new Team(name, country);
        team.setId(id);
        return team;
    }
}

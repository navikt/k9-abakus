package no.nav.k9.abakus.iay.tjeneste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import no.nav.abakus.iaygrunnlag.request.Dataset;
import no.nav.k9.abakus.domene.iay.Arbeidsgiver;
import no.nav.k9.abakus.domene.iay.InntektArbeidYtelseAggregat;
import no.nav.k9.abakus.domene.iay.InntektArbeidYtelseAggregatBuilder;
import no.nav.k9.abakus.domene.iay.InntektArbeidYtelseGrunnlag;
import no.nav.k9.abakus.domene.iay.InntektArbeidYtelseGrunnlagBuilder;
import no.nav.k9.abakus.domene.iay.InntektArbeidYtelseRepository;
import no.nav.k9.abakus.domene.iay.InntektsmeldingAggregat;
import no.nav.k9.abakus.domene.iay.VersjonType;
import no.nav.k9.abakus.domene.iay.arbeidsforhold.ArbeidsforholdInformasjon;
import no.nav.k9.abakus.domene.iay.arbeidsforhold.ArbeidsforholdInformasjonBuilder;
import no.nav.k9.abakus.domene.iay.arbeidsforhold.ArbeidsforholdReferanse;
import no.nav.k9.abakus.domene.iay.inntektsmelding.Inntektsmelding;
import no.nav.k9.abakus.domene.iay.inntektsmelding.InntektsmeldingBuilder;
import no.nav.k9.abakus.domene.iay.søknad.OppgittOpptjening;
import no.nav.k9.abakus.domene.iay.søknad.OppgittOpptjeningBuilder;
import no.nav.k9.abakus.iay.InntektArbeidYtelseTjeneste;
import no.nav.k9.abakus.kobling.KoblingReferanse;
import no.nav.k9.abakus.typer.EksternArbeidsforholdRef;
import no.nav.k9.abakus.typer.InternArbeidsforholdRef;
import no.nav.k9.abakus.typer.JournalpostId;
import no.nav.k9.abakus.typer.OrgNummer;

class InntektArbeidYtelseTjenesteTest {

    private Arbeidsgiver arbeidsgiver = Arbeidsgiver.virksomhet(new OrgNummer(OrgNummer.KUNSTIG_ORG));
    private InternArbeidsforholdRef internRef = InternArbeidsforholdRef.nyRef();

    @ParameterizedTest
    @EnumSource(Dataset.class)
    void skal_kopiere_valgt_datasett_og_beholde_resten(Dataset dataset) {
        var fraGrunnlag = nyttGrunnlag(dataset == Dataset.OPPGITT_OPPTJENING_V2, "1");
        var tilGrunnlag = nyttGrunnlag(dataset == Dataset.OPPGITT_OPPTJENING_V2, "2");
        var fraKobling = new KoblingReferanse(UUID.randomUUID());
        var tilKobling = new KoblingReferanse(UUID.randomUUID());
        var repository = Mockito.mock(InntektArbeidYtelseRepository.class);
        Mockito.when(repository.hentInntektArbeidYtelseGrunnlagForBehandling(fraKobling)).thenReturn(Optional.of(fraGrunnlag));
        Mockito.when(repository.hentInntektArbeidYtelseGrunnlagForBehandling(tilKobling)).thenReturn(Optional.of(tilGrunnlag));

        new InntektArbeidYtelseTjeneste(repository).kopierGrunnlagFraBehandlingOgBeholdResten(fraKobling, tilKobling, EnumSet.of(dataset));

        var lagret = hentLagretGrunnlag(repository, tilKobling);
        assertThat(lagret.getRegisterVersjon().orElseThrow())
            .isSameAs((dataset == Dataset.REGISTER ? fraGrunnlag : tilGrunnlag).getRegisterVersjon().orElseThrow());
        assertThat(lagret.getSaksbehandletVersjon().orElseThrow())
            .isSameAs((dataset == Dataset.OVERSTYRT ? fraGrunnlag : tilGrunnlag).getSaksbehandletVersjon().orElseThrow());
        assertThat(lagret.getArbeidsforholdInformasjon().orElseThrow())
            .isSameAs((dataset == Dataset.OVERSTYRT ? fraGrunnlag : tilGrunnlag).getArbeidsforholdInformasjon().orElseThrow());
        assertThat(lagret.getInntektsmeldinger().orElseThrow())
            .isSameAs((dataset == Dataset.INNTEKTSMELDING ? fraGrunnlag : tilGrunnlag).getInntektsmeldinger().orElseThrow());
        assertThat(lagret.getOppgittOpptjening().orElse(null))
            .isSameAs((dataset == Dataset.OPPGITT_OPPTJENING ? fraGrunnlag : tilGrunnlag).getOppgittOpptjening().orElse(null));
        assertThat(lagret.getOverstyrtOppgittOpptjening().orElse(null))
            .isSameAs((dataset == Dataset.OVERSTYRT_OPPGITT_OPPTJENING ? fraGrunnlag : tilGrunnlag).getOverstyrtOppgittOpptjening().orElse(null));
        assertThat(lagret.getOppgittOpptjeningAggregat().orElse(null))
            .isSameAs((dataset == Dataset.OPPGITT_OPPTJENING_V2 ? fraGrunnlag : tilGrunnlag).getOppgittOpptjeningAggregat().orElse(null));
        assertThat(lagret.getArbeidsforholdInformasjon().orElseThrow().getArbeidsforholdReferanser())
            .extracting(ArbeidsforholdReferanse::getEksternReferanse)
            .containsExactlyElementsOf((dataset == Dataset.OVERSTYRT ? fraGrunnlag : tilGrunnlag)
                .getArbeidsforholdInformasjon().orElseThrow().getArbeidsforholdReferanser().stream()
                .map(ArbeidsforholdReferanse::getEksternReferanse).toList());
        assertThat(lagret.getInntektsmeldinger().orElseThrow().getInntektsmeldinger())
            .extracting(Inntektsmelding::getJournalpostId)
            .containsExactly(new JournalpostId(dataset == Dataset.INNTEKTSMELDING ? "1" : "2"));
        assertThat(lagret.getOppgittOpptjening().map(OppgittOpptjening::getEksternReferanse))
            .isEqualTo((dataset == Dataset.OPPGITT_OPPTJENING ? fraGrunnlag : tilGrunnlag)
                .getOppgittOpptjening().map(OppgittOpptjening::getEksternReferanse));
        assertThat(lagret.getOverstyrtOppgittOpptjening().map(OppgittOpptjening::getEksternReferanse))
            .isEqualTo((dataset == Dataset.OVERSTYRT_OPPGITT_OPPTJENING ? fraGrunnlag : tilGrunnlag)
                .getOverstyrtOppgittOpptjening().map(OppgittOpptjening::getEksternReferanse));
        assertThat(lagret.getOppgittOpptjeningAggregat().map(a -> a.getOppgitteOpptjeninger().stream()
            .map(OppgittOpptjening::getEksternReferanse).toList()))
            .isEqualTo((dataset == Dataset.OPPGITT_OPPTJENING_V2 ? fraGrunnlag : tilGrunnlag)
                .getOppgittOpptjeningAggregat().map(a -> a.getOppgitteOpptjeninger().stream()
                    .map(OppgittOpptjening::getEksternReferanse).toList()));
    }

    @Test
    void skal_kopiere_opprettet_tidspunkt_fra_eksisterende_grunnlag() {
        var fraBuilder = InntektArbeidYtelseGrunnlagBuilder.ny(UUID.randomUUID(), LocalDateTime.of(2026, 1, 1, 12, 0));
        fraBuilder.medRegister(InntektArbeidYtelseAggregatBuilder.oppdatere(Optional.empty(), VersjonType.REGISTER));
        var fraGrunnlag = fraBuilder.build();
        var opprettetTidspunkt = LocalDateTime.of(2026, 2, 1, 12, 0);
        var tilGrunnlag = InntektArbeidYtelseGrunnlagBuilder.ny(UUID.randomUUID(), opprettetTidspunkt).build();
        var fraKobling = new KoblingReferanse(UUID.randomUUID());
        var tilKobling = new KoblingReferanse(UUID.randomUUID());
        var repository = Mockito.mock(InntektArbeidYtelseRepository.class);
        Mockito.when(repository.hentInntektArbeidYtelseGrunnlagForBehandling(fraKobling)).thenReturn(Optional.of(fraGrunnlag));
        Mockito.when(repository.hentInntektArbeidYtelseGrunnlagForBehandling(tilKobling)).thenReturn(Optional.of(tilGrunnlag));

        new InntektArbeidYtelseTjeneste(repository).kopierGrunnlagFraBehandlingOgBeholdResten(fraKobling, tilKobling,
            EnumSet.of(Dataset.REGISTER));

        var lagret = hentLagretGrunnlag(repository, tilKobling);
        assertThat(lagret.getOpprettetTidspunkt()).isEqualTo(opprettetTidspunkt);
        assertThat(lagret.getRegisterVersjon().orElseThrow()).isSameAs(fraGrunnlag.getRegisterVersjon().orElseThrow());
    }

    @Test
    void skal_beholde_oppgitt_opptjening_v2_naar_register_kopieres() {
        var fraGrunnlag = nyttGrunnlag(true, "1");
        var tilGrunnlag = nyttGrunnlag(true, "2");
        var fraKobling = new KoblingReferanse(UUID.randomUUID());
        var tilKobling = new KoblingReferanse(UUID.randomUUID());
        var repository = Mockito.mock(InntektArbeidYtelseRepository.class);
        Mockito.when(repository.hentInntektArbeidYtelseGrunnlagForBehandling(fraKobling)).thenReturn(Optional.of(fraGrunnlag));
        Mockito.when(repository.hentInntektArbeidYtelseGrunnlagForBehandling(tilKobling)).thenReturn(Optional.of(tilGrunnlag));

        new InntektArbeidYtelseTjeneste(repository).kopierGrunnlagFraBehandlingOgBeholdResten(fraKobling, tilKobling,
            EnumSet.of(Dataset.REGISTER));

        var lagret = hentLagretGrunnlag(repository, tilKobling);
        assertThat(lagret.getOppgittOpptjeningAggregat().orElseThrow())
            .isSameAs(tilGrunnlag.getOppgittOpptjeningAggregat().orElseThrow());
        assertThat(lagret.getOppgittOpptjeningAggregat().orElseThrow().getOppgitteOpptjeninger())
            .extracting(OppgittOpptjening::getEksternReferanse)
            .containsExactlyElementsOf(tilGrunnlag.getOppgittOpptjeningAggregat().orElseThrow().getOppgitteOpptjeninger().stream()
                .map(OppgittOpptjening::getEksternReferanse).toList());
        assertThat(lagret.getOppgittOpptjeningAggregat().orElseThrow().getOppgitteOpptjeninger())
            .extracting(OppgittOpptjening::getJournalpostId).containsExactly(new JournalpostId("2"));
    }

    @Test
    void skal_beholde_eksisterende_data_naar_ingen_datasett_er_valgt() {
        var fraGrunnlag = nyttGrunnlag(false, "1");
        var tilGrunnlag = nyttGrunnlag(false, "2");
        var fraKobling = new KoblingReferanse(UUID.randomUUID());
        var tilKobling = new KoblingReferanse(UUID.randomUUID());
        var repository = Mockito.mock(InntektArbeidYtelseRepository.class);
        Mockito.when(repository.hentInntektArbeidYtelseGrunnlagForBehandling(fraKobling)).thenReturn(Optional.of(fraGrunnlag));
        Mockito.when(repository.hentInntektArbeidYtelseGrunnlagForBehandling(tilKobling)).thenReturn(Optional.of(tilGrunnlag));

        new InntektArbeidYtelseTjeneste(repository).kopierGrunnlagFraBehandlingOgBeholdResten(fraKobling, tilKobling, Set.of());

        var lagret = hentLagretGrunnlag(repository, tilKobling);
        assertThat(lagret.getRegisterVersjon().orElseThrow().getEksternReferanse())
            .isEqualTo(tilGrunnlag.getRegisterVersjon().orElseThrow().getEksternReferanse());
        assertThat(lagret.getSaksbehandletVersjon().orElseThrow().getEksternReferanse())
            .isEqualTo(tilGrunnlag.getSaksbehandletVersjon().orElseThrow().getEksternReferanse());
        assertThat(lagret.getOppgittOpptjening().orElseThrow().getEksternReferanse())
            .isEqualTo(tilGrunnlag.getOppgittOpptjening().orElseThrow().getEksternReferanse());
        assertThat(lagret.getOverstyrtOppgittOpptjening().orElseThrow().getEksternReferanse())
            .isEqualTo(tilGrunnlag.getOverstyrtOppgittOpptjening().orElseThrow().getEksternReferanse());
        assertThat(lagret.getInntektsmeldinger().orElseThrow().getInntektsmeldinger())
            .extracting(Inntektsmelding::getJournalpostId).containsExactly(new JournalpostId("2"));
        assertThat(lagret.getArbeidsforholdInformasjon().orElseThrow().getArbeidsforholdReferanser())
            .extracting(ArbeidsforholdReferanse::getEksternReferanse)
            .containsExactly(EksternArbeidsforholdRef.ref("2"));
    }

    @Test
    void skal_kopiere_valgte_deler_naar_mottaker_ikke_har_grunnlag() {
        var fraGrunnlag = nyttGrunnlag(false, "1");
        var fraKobling = new KoblingReferanse(UUID.randomUUID());
        var tilKobling = new KoblingReferanse(UUID.randomUUID());
        var repository = Mockito.mock(InntektArbeidYtelseRepository.class);
        Mockito.when(repository.hentInntektArbeidYtelseGrunnlagForBehandling(fraKobling)).thenReturn(Optional.of(fraGrunnlag));
        Mockito.when(repository.hentInntektArbeidYtelseGrunnlagForBehandling(tilKobling)).thenReturn(Optional.empty());

        new InntektArbeidYtelseTjeneste(repository).kopierGrunnlagFraBehandlingOgBeholdResten(fraKobling, tilKobling,
            EnumSet.of(Dataset.REGISTER));

        var lagret = hentLagretGrunnlag(repository, tilKobling);
        assertThat(lagret.getRegisterVersjon().orElseThrow().getEksternReferanse())
            .isEqualTo(fraGrunnlag.getRegisterVersjon().orElseThrow().getEksternReferanse());
        assertThat(lagret.getSaksbehandletVersjon()).isEmpty();
        assertThat(lagret.getInntektsmeldinger()).isEmpty();
        assertThat(lagret.getOppgittOpptjening()).isEmpty();
        assertThat(lagret.getOverstyrtOppgittOpptjening()).isEmpty();
        assertThat(lagret.getOppgittOpptjeningAggregat()).isEmpty();
    }

    @Test
    void skal_fjerne_valgt_datasett_naar_det_mangler_i_kildegrunnlaget() {
        var fraGrunnlag = InntektArbeidYtelseGrunnlagBuilder.nytt().build();
        var tilGrunnlag = nyttGrunnlag(false, "2");
        var fraKobling = new KoblingReferanse(UUID.randomUUID());
        var tilKobling = new KoblingReferanse(UUID.randomUUID());
        var repository = Mockito.mock(InntektArbeidYtelseRepository.class);
        Mockito.when(repository.hentInntektArbeidYtelseGrunnlagForBehandling(fraKobling)).thenReturn(Optional.of(fraGrunnlag));
        Mockito.when(repository.hentInntektArbeidYtelseGrunnlagForBehandling(tilKobling)).thenReturn(Optional.of(tilGrunnlag));

        new InntektArbeidYtelseTjeneste(repository).kopierGrunnlagFraBehandlingOgBeholdResten(fraKobling, tilKobling,
            EnumSet.of(Dataset.REGISTER));

        var lagret = hentLagretGrunnlag(repository, tilKobling);
        assertThat(lagret.getRegisterVersjon()).isEmpty();
        assertThat(lagret.getInntektsmeldinger().orElseThrow().getInntektsmeldinger())
            .extracting(Inntektsmelding::getJournalpostId).containsExactly(new JournalpostId("2"));
    }

    @Test
    void skal_ikke_lagre_naar_kildegrunnlaget_mangler() {
        var fraKobling = new KoblingReferanse(UUID.randomUUID());
        var tilKobling = new KoblingReferanse(UUID.randomUUID());
        var repository = Mockito.mock(InntektArbeidYtelseRepository.class);
        Mockito.when(repository.hentInntektArbeidYtelseGrunnlagForBehandling(fraKobling)).thenReturn(Optional.empty());
        Mockito.when(repository.hentInntektArbeidYtelseGrunnlagForBehandling(tilKobling))
            .thenReturn(Optional.of(nyttGrunnlag(false, "2")));

        new InntektArbeidYtelseTjeneste(repository).kopierGrunnlagFraBehandlingOgBeholdResten(fraKobling, tilKobling,
            EnumSet.allOf(Dataset.class));

        Mockito.verify(repository, Mockito.never()).lagre(any(KoblingReferanse.class), any(InntektArbeidYtelseGrunnlagBuilder.class));
    }

    private InntektArbeidYtelseGrunnlag nyttGrunnlag(boolean brukOppgittOpptjeningV2, String journalpostId) {
        var builder = InntektArbeidYtelseGrunnlagBuilder.nytt();
        builder.medRegister(InntektArbeidYtelseAggregatBuilder.oppdatere(Optional.empty(), VersjonType.REGISTER));
        builder.medSaksbehandlet(InntektArbeidYtelseAggregatBuilder.oppdatere(Optional.empty(), VersjonType.SAKSBEHANDLET));
        builder.setInntektsmeldinger(new InntektsmeldingAggregat(List.of(
            nyInntektsmelding(LocalDateTime.of(2026, 1, 1, 12, 0), journalpostId))));
        var informasjon = ArbeidsforholdInformasjonBuilder.builder(Optional.empty());
        informasjon.leggTilNyReferanse(new ArbeidsforholdReferanse(arbeidsgiver, internRef, EksternArbeidsforholdRef.ref(journalpostId)));
        builder.medInformasjon(informasjon.build());
        if (brukOppgittOpptjeningV2) {
            builder.leggTilOppgittOpptjening(OppgittOpptjeningBuilder.ny().medJournalpostId(new JournalpostId(journalpostId)));
        } else {
            builder.medOppgittOpptjening(OppgittOpptjeningBuilder.ny());
            builder.medOverstyrtOppgittOpptjening(OppgittOpptjeningBuilder.ny());
        }
        return builder.build();
    }

    private InntektArbeidYtelseGrunnlag hentLagretGrunnlag(InntektArbeidYtelseRepository repository, KoblingReferanse tilKobling) {
        var captor = ArgumentCaptor.forClass(InntektArbeidYtelseGrunnlagBuilder.class);
        Mockito.verify(repository).lagre(eq(tilKobling), captor.capture());
        return captor.getValue().build();
    }

    @Test
    void skal_kopiere_iay_grunnlag() {

        // Arrange
        LocalDateTime innsendingstidspunkt = LocalDateTime.now().minusDays(10);
        var nå = nyInntektsmelding(innsendingstidspunkt, "1");
        var ny = nyInntektsmelding(innsendingstidspunkt.plusDays(1), "2");
        var gammel = nyInntektsmelding(innsendingstidspunkt.minusDays(1), "3");

        var iaygBuilder = InntektArbeidYtelseGrunnlagBuilder.nytt();
        iaygBuilder.setInntektsmeldinger(new InntektsmeldingAggregat(List.of(gammel, nå)));

        var iayr = Mockito.spy(new InntektArbeidYtelseRepository(Mockito.mock(EntityManager.class)));
        Mockito.doNothing().when(iayr).lagre(any(KoblingReferanse.class), any(InntektArbeidYtelseGrunnlagBuilder.class));

        Mockito.doAnswer(i -> Optional.of(iaygBuilder.build())).when(iayr).hentInntektArbeidYtelseGrunnlagForBehandling(any());
        Mockito.doReturn(Map.of(gammel, nyArbeidsforholdInformasjon(), ny, nyArbeidsforholdInformasjon()))
            .when(iayr)
            .hentArbeidsforholdInfoInntektsmeldingerMapFor(any(), any(), any());

        // Act
        var iayt = new InntektArbeidYtelseTjeneste(iayr);
        iayt.kopierGrunnlagFraEksisterendeBehandling(null, null, null, new KoblingReferanse(UUID.randomUUID()),
            new KoblingReferanse(UUID.randomUUID()),
            EnumSet.of(Dataset.OPPGITT_OPPTJENING, Dataset.INNTEKTSMELDING, Dataset.REGISTER, Dataset.OVERSTYRT));

        // Assert
        ArgumentCaptor<InntektArbeidYtelseGrunnlagBuilder> iaygBuilderCaptor = ArgumentCaptor.forClass(InntektArbeidYtelseGrunnlagBuilder.class);
        Mockito.verify(iayr).lagre(any(KoblingReferanse.class), iaygBuilderCaptor.capture());
        var lagret = iaygBuilderCaptor.getValue();
        var nyIay = lagret.build(); // denne skal aldri ha vært kalt siden vi stubbet ut
        assertThat(nyIay).isNotNull();
        assertThat(nyIay.getInntektsmeldinger()).isPresent();
        var sisteInntektsmeldinger = nyIay.getInntektsmeldinger().get().getInntektsmeldinger();
        assertThat(sisteInntektsmeldinger).hasSize(1);
        var sisteIms = sisteInntektsmeldinger.get(0);
        //Assert skal kun ha siste inntektsmelding siden alle 3 hadde samme arbeidsgiver
        assertThat(sisteIms.getInnsendingstidspunkt()).isEqualTo(ny.getInnsendingstidspunkt());
    }


    @Test
    void skal_kopiere_inntektsmelding_og_ekstern_ref_hvis_finnes_paa_ny() {

        // Arrange
        LocalDateTime innsendingstidspunkt = LocalDateTime.now().minusDays(10);
        var nå = nyInntektsmelding(innsendingstidspunkt, "1");
        var ny = nyInntektsmeldingMedReferanse(innsendingstidspunkt.plusDays(1), "2");
        var gammel = nyInntektsmelding(innsendingstidspunkt.minusDays(1), "3");

        var iaygBuilder = InntektArbeidYtelseGrunnlagBuilder.nytt();
        iaygBuilder.setInntektsmeldinger(new InntektsmeldingAggregat(List.of(gammel, nå)));

        var iayr = Mockito.spy(new InntektArbeidYtelseRepository(Mockito.mock(EntityManager.class)));
        Mockito.doNothing().when(iayr).lagre(any(KoblingReferanse.class), any(InntektArbeidYtelseGrunnlagBuilder.class));

        Mockito.doAnswer(i -> Optional.of(iaygBuilder.build())).when(iayr).hentInntektArbeidYtelseGrunnlagForBehandling(any());
        Mockito.doReturn(Map.of(gammel, nyArbeidsforholdInformasjon(), ny, nyArbeidsforholdInformasjonMedReferanse()))
            .when(iayr)
            .hentArbeidsforholdInfoInntektsmeldingerMapFor(any(), any(), any());

        // Act
        var iayt = new InntektArbeidYtelseTjeneste(iayr);
        iayt.kopierGrunnlagFraEksisterendeBehandling(null, null, null, new KoblingReferanse(UUID.randomUUID()),
            new KoblingReferanse(UUID.randomUUID()),
            EnumSet.of(Dataset.OPPGITT_OPPTJENING, Dataset.INNTEKTSMELDING, Dataset.REGISTER, Dataset.OVERSTYRT));

        // Assert
        ArgumentCaptor<InntektArbeidYtelseGrunnlagBuilder> iaygBuilderCaptor = ArgumentCaptor.forClass(InntektArbeidYtelseGrunnlagBuilder.class);
        Mockito.verify(iayr).lagre(any(KoblingReferanse.class), iaygBuilderCaptor.capture());
        var lagret = iaygBuilderCaptor.getValue();
        var nyIay = lagret.build(); // denne skal aldri ha vært kalt siden vi stubbet ut
        assertThat(nyIay).isNotNull();
        assertThat(nyIay.getInntektsmeldinger()).isPresent();
        var sisteInntektsmeldinger = nyIay.getInntektsmeldinger().get().getInntektsmeldinger();
        assertThat(sisteInntektsmeldinger).hasSize(1);
        var sisteIms = sisteInntektsmeldinger.get(0);
        nyIay.getArbeidsforholdInformasjon();
        //Assert skal kun ha siste inntektsmelding siden alle 3 hadde samme arbeidsgiver
        assertThat(sisteIms.getInnsendingstidspunkt()).isEqualTo(ny.getInnsendingstidspunkt());
    }

    @Test
    void skal_kopiere_inntektsmelding_og_ekstern_ref_hvis_finnes_fra_for() {

        // Arrange
        LocalDateTime innsendingstidspunkt = LocalDateTime.now().minusDays(10);
        var nå = nyInntektsmelding(innsendingstidspunkt, "1");
        var ny = nyInntektsmelding(innsendingstidspunkt.plusDays(1), "2");
        var gammel = nyInntektsmeldingMedReferanse(innsendingstidspunkt.minusDays(1), "3");

        var iaygBuilder = InntektArbeidYtelseGrunnlagBuilder.nytt();
        iaygBuilder.setInntektsmeldinger(new InntektsmeldingAggregat(List.of(gammel, nå)));

        var iayr = Mockito.spy(new InntektArbeidYtelseRepository(Mockito.mock(EntityManager.class)));
        Mockito.doNothing().when(iayr).lagre(any(KoblingReferanse.class), any(InntektArbeidYtelseGrunnlagBuilder.class));

        Mockito.doAnswer(i -> Optional.of(iaygBuilder.build())).when(iayr).hentInntektArbeidYtelseGrunnlagForBehandling(any());
        Mockito.doReturn(Map.of(gammel, nyArbeidsforholdInformasjonMedReferanse(), ny, nyArbeidsforholdInformasjon()))
            .when(iayr)
            .hentArbeidsforholdInfoInntektsmeldingerMapFor(any(), any(), any());

        // Act
        var iayt = new InntektArbeidYtelseTjeneste(iayr);
        iayt.kopierGrunnlagFraEksisterendeBehandling(null, null, null, new KoblingReferanse(UUID.randomUUID()),
            new KoblingReferanse(UUID.randomUUID()),
            EnumSet.of(Dataset.OPPGITT_OPPTJENING, Dataset.INNTEKTSMELDING, Dataset.REGISTER, Dataset.OVERSTYRT));

        // Assert
        ArgumentCaptor<InntektArbeidYtelseGrunnlagBuilder> iaygBuilderCaptor = ArgumentCaptor.forClass(InntektArbeidYtelseGrunnlagBuilder.class);
        Mockito.verify(iayr).lagre(any(KoblingReferanse.class), iaygBuilderCaptor.capture());
        var lagret = iaygBuilderCaptor.getValue();
        var nyIay = lagret.build(); // denne skal aldri ha vært kalt siden vi stubbet ut
        assertThat(nyIay).isNotNull();
        assertThat(nyIay.getInntektsmeldinger()).isPresent();
        var sisteInntektsmeldinger = nyIay.getInntektsmeldinger().get().getInntektsmeldinger();
        assertThat(sisteInntektsmeldinger).hasSize(1);
        var sisteIms = sisteInntektsmeldinger.get(0);
        //Assert skal kun ha siste inntektsmelding siden alle 3 hadde samme arbeidsgiver
        assertThat(sisteIms.getInnsendingstidspunkt()).isEqualTo(ny.getInnsendingstidspunkt());
    }

    private Inntektsmelding nyInntektsmeldingMedReferanse(LocalDateTime innsendingstidspunkt, String journalpostId) {
        return InntektsmeldingBuilder.builder()
            .medInnsendingstidspunkt(innsendingstidspunkt)
            .medJournalpostId(journalpostId)
            .medArbeidsgiver(arbeidsgiver)
            .medArbeidsforholdId(internRef)
            .build();
    }


    private Inntektsmelding nyInntektsmelding(LocalDateTime innsendingstidspunkt, String journalpostId) {
        return InntektsmeldingBuilder.builder()
            .medInnsendingstidspunkt(innsendingstidspunkt)
            .medJournalpostId(journalpostId)
            .medArbeidsgiver(arbeidsgiver)
            .build();
    }

    private ArbeidsforholdInformasjon nyArbeidsforholdInformasjonMedReferanse() {

        var builder = ArbeidsforholdInformasjonBuilder.builder(Optional.empty());
        builder.leggTilNyReferanse(new ArbeidsforholdReferanse(arbeidsgiver, internRef, EksternArbeidsforholdRef.ref("gammelt_referanse")));
        return builder.build();
    }

    private ArbeidsforholdInformasjon nyArbeidsforholdInformasjon() {
        return ArbeidsforholdInformasjonBuilder.builder(Optional.empty()).build();
    }
}

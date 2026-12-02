package no.nav.k9.abakus.iay.tjeneste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import no.nav.abakus.iaygrunnlag.AktørIdPersonident;
import no.nav.abakus.iaygrunnlag.kodeverk.YtelseType;
import no.nav.abakus.iaygrunnlag.request.Dataset;
import no.nav.k9.abakus.iay.InntektArbeidYtelseTjeneste;
import no.nav.k9.abakus.kobling.Kobling;
import no.nav.k9.abakus.kobling.KoblingReferanse;
import no.nav.k9.abakus.kobling.KoblingTjeneste;
import no.nav.k9.abakus.typer.AktørId;
import no.nav.k9.abakus.typer.Saksnummer;

class GrunnlagRestTjenesteTest {

    private static final String AKTØR_ID = "1234567890123";
    private static final String ANNEN_AKTØR_ID = "1234567890124";
    private static final YtelseType YTELSE_TYPE = YtelseType.FORELDREPENGER;

    private final InntektArbeidYtelseTjeneste iayTjeneste = mock(InntektArbeidYtelseTjeneste.class);
    private final KoblingTjeneste koblingTjeneste = mock(KoblingTjeneste.class);
    private final GrunnlagRestTjeneste tjeneste = new GrunnlagRestTjeneste(iayTjeneste, koblingTjeneste);

    private UUID fraReferanse;
    private UUID tilReferanse;

    @BeforeEach
    void setUp() {
        fraReferanse = UUID.randomUUID();
        tilReferanse = UUID.randomUUID();
    }

    @Test
    void kopiererNårBeggeKoblingerTilhørerAktørOgYtelse() {
        when(koblingTjeneste.hentFor(new KoblingReferanse(fraReferanse)))
            .thenReturn(Optional.of(kobling(fraReferanse, AKTØR_ID, YTELSE_TYPE)));
        when(koblingTjeneste.hentFor(new KoblingReferanse(tilReferanse)))
            .thenReturn(Optional.of(kobling(tilReferanse, AKTØR_ID, YTELSE_TYPE)));

        var response = tjeneste.kopierDelvisOgLagre(request());

        assertThat(response.getStatus()).isEqualTo(200);
        verify(iayTjeneste).kopierGrunnlagFraBehandlingOgBeholdResten(
            new KoblingReferanse(fraReferanse), new KoblingReferanse(tilReferanse), Set.of(Dataset.REGISTER));
    }

    @Test
    void avviserNårKildeKoblingTilhørerEnAnnenAktør() {
        when(koblingTjeneste.hentFor(new KoblingReferanse(fraReferanse)))
            .thenReturn(Optional.of(kobling(fraReferanse, ANNEN_AKTØR_ID, YTELSE_TYPE)));

        assertThatThrownBy(() -> tjeneste.kopierDelvisOgLagre(request()))
            .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(iayTjeneste);
    }

    @Test
    void avviserNårMålKoblingHarEnAnnenYtelse() {
        when(koblingTjeneste.hentFor(new KoblingReferanse(fraReferanse)))
            .thenReturn(Optional.of(kobling(fraReferanse, AKTØR_ID, YTELSE_TYPE)));
        when(koblingTjeneste.hentFor(new KoblingReferanse(tilReferanse)))
            .thenReturn(Optional.of(kobling(tilReferanse, AKTØR_ID, YtelseType.ENGANGSTØNAD)));

        assertThatThrownBy(() -> tjeneste.kopierDelvisOgLagre(request()))
            .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(iayTjeneste);
    }

    @Test
    void avviserNårMålKoblingTilhørerEnAnnenAktør() {
        when(koblingTjeneste.hentFor(new KoblingReferanse(fraReferanse)))
            .thenReturn(Optional.of(kobling(fraReferanse, AKTØR_ID, YTELSE_TYPE)));
        when(koblingTjeneste.hentFor(new KoblingReferanse(tilReferanse)))
            .thenReturn(Optional.of(kobling(tilReferanse, ANNEN_AKTØR_ID, YTELSE_TYPE)));

        assertThatThrownBy(() -> tjeneste.kopierDelvisOgLagre(request()))
            .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(iayTjeneste);
    }

    private GrunnlagRestTjeneste.KopierGrunnlagRequestAbac request() {
        return new GrunnlagRestTjeneste.KopierGrunnlagRequestAbac("sak", tilReferanse, fraReferanse, YTELSE_TYPE,
            new AktørIdPersonident(AKTØR_ID), Set.of(Dataset.REGISTER));
    }

    private Kobling kobling(UUID referanse, String aktørId, YtelseType ytelseType) {
        return new Kobling(ytelseType, new Saksnummer("sak"), new KoblingReferanse(referanse), new AktørId(aktørId));
    }
}

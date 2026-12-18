package no.nav.k9.abakus.registerdata.inntekt.sigrun.klient;

import static java.net.HttpURLConnection.HTTP_INTERNAL_ERROR;
import static java.net.HttpURLConnection.HTTP_NOT_FOUND;
import static no.nav.k9.abakus.registerdata.inntekt.sigrun.klient.Rettighetspakke.AKTIVITETSPENGER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.time.Year;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import no.nav.k9.felles.exception.HttpStatuskodeException;
import no.nav.k9.felles.integrasjon.rest.SystemUserOidcRestClient;

class SigrunRestClientTest {

    private static final String FNR = "12345678910";
    private static final URI URL = URI.create("https://sigrun.example/api/v1/pensjonsgivendeinntektforfolketrygden");

    private final SystemUserOidcRestClient restClient = mock(SystemUserOidcRestClient.class);
    private final SigrunRestClient sigrun = new SigrunRestClient(restClient, URL.toString());

    @ParameterizedTest
    @CsvSource({
        "OMSORGSPENGER_PLEIEPENGER, 2016",
        "AKTIVITETSPENGER, 2022"
    })
    void skal_ikke_kalle_sigrun_for_året_før_første_gyldige_år(Rettighetspakke rettighetspakke, int år) {
        assertThat(sigrun.hentPensjonsgivendeInntektForFolketrygden(FNR, Year.of(år), rettighetspakke)).isEmpty();
        verifyNoInteractions(restClient);
    }

    @ParameterizedTest
    @CsvSource({
        "OMSORGSPENGER_PLEIEPENGER, 2017, navpleieogomsorgspenger",
        "AKTIVITETSPENGER, 2023, navaktivitetspengerforunge"
    })
    void skal_hente_inntekt_for_første_gyldige_år(Rettighetspakke rettighetspakke, int år, String eksternkode) {
        var request = new PensjonsgivendeInntektForFolketrygdenRequest(FNR, Integer.toString(år), eksternkode);
        var respons = new PgiFolketrygdenResponse(FNR, år, List.of());
        when(restClient.postReturnsOptional(URL, request, PgiFolketrygdenResponse.class)).thenReturn(Optional.of(respons));

        assertThat(sigrun.hentPensjonsgivendeInntektForFolketrygden(FNR, Year.of(år), rettighetspakke)).contains(respons);
    }

    @Test
    void skal_returnere_tomt_svar_ved_404() {
        simulerHttpFeil(HTTP_NOT_FOUND);

        assertThat(sigrun.hentPensjonsgivendeInntektForFolketrygden(FNR, Year.of(2023), AKTIVITETSPENGER)).isEmpty();
    }

    @Test
    void skal_kaste_serverfeil_videre() {
        var feil = simulerHttpFeil(HTTP_INTERNAL_ERROR);

        assertThatThrownBy(() -> sigrun.hentPensjonsgivendeInntektForFolketrygden(FNR, Year.of(2023), AKTIVITETSPENGER))
            .isSameAs(feil);
    }

    private HttpStatuskodeException simulerHttpFeil(int statuskode) {
        var feil = new HttpStatuskodeException(Integer.toString(statuskode), "Feil fra Sigrun", statuskode);
        when(restClient.postReturnsOptional(eq(URL), any(PensjonsgivendeInntektForFolketrygdenRequest.class),
            eq(PgiFolketrygdenResponse.class))).thenThrow(feil);
        return feil;
    }
}

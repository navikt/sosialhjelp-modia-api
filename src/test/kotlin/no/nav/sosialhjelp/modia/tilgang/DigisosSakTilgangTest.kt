package no.nav.sosialhjelp.modia.tilgang

import io.mockk.called
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import no.nav.sosialhjelp.api.fiks.DigisosSak
import no.nav.sosialhjelp.api.fiks.exceptions.FiksNotFoundException
import no.nav.sosialhjelp.modia.app.exceptions.ExceptionHandler
import no.nav.sosialhjelp.modia.digisossak.fiks.FiksClient
import no.nav.sosialhjelp.modia.logging.Access
import no.nav.sosialhjelp.modia.logging.AuditService
import no.nav.sosialhjelp.modia.person.pdl.Adressebeskyttelse
import no.nav.sosialhjelp.modia.person.pdl.Gradering
import no.nav.sosialhjelp.modia.person.pdl.PdlClient
import no.nav.sosialhjelp.modia.person.pdl.PdlHentPerson
import no.nav.sosialhjelp.modia.person.pdl.PdlPerson
import no.nav.sosialhjelp.modia.soknad.dokumentasjonkrav.DokumentasjonkravController
import no.nav.sosialhjelp.modia.soknad.hendelser.HendelseController
import no.nav.sosialhjelp.modia.soknad.noekkelinfo.NoekkelinfoController
import no.nav.sosialhjelp.modia.soknad.oppgave.OppgaveController
import no.nav.sosialhjelp.modia.soknad.saksstatus.SaksStatusController
import no.nav.sosialhjelp.modia.soknad.saksstatus.SaksStatusResponse
import no.nav.sosialhjelp.modia.soknad.saksstatus.SaksStatusService
import no.nav.sosialhjelp.modia.soknad.vedlegg.VedleggController
import no.nav.sosialhjelp.modia.soknad.vilkar.VilkarController
import no.nav.sosialhjelp.modia.soknadoversikt.SoknadsoversiktController
import no.nav.sosialhjelp.modia.tilgang.skjermedepersoner.SkjermedePersonerClient
import no.nav.sosialhjelp.modia.utbetalinger.UtbetalingerController
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.http.HttpHeaders.AUTHORIZATION
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import java.time.LocalDate

internal class DigisosSakTilgangTest {
    private val fiksClient: FiksClient = mockk()
    private val pdlClient: PdlClient = mockk()
    private val skjermedePersonerClient: SkjermedePersonerClient = mockk()
    private val auditService: AuditService = mockk()
    private val tilgang = TilgangskontrollService(pdlClient, skjermedePersonerClient, auditService, fiksClient)
    private val saksStatusService: SaksStatusService = mockk()
    private val sak: DigisosSak = mockk()
    private val mvc =
        MockMvcBuilders
            .standaloneSetup(
                SoknadsoversiktController(fiksClient, mockk(), mockk(), mockk(), tilgang),
                UtbetalingerController(mockk(), tilgang),
                SaksStatusController(saksStatusService, tilgang),
                OppgaveController(mockk(), tilgang),
                VedleggController(mockk(), tilgang),
                VilkarController(mockk(), tilgang),
                NoekkelinfoController(mockk(), tilgang),
                DokumentasjonkravController(mockk(), tilgang),
                HendelseController(mockk(), tilgang),
            ).setControllerAdvice(ExceptionHandler())
            .build()

    @BeforeEach
    fun init() {
        every { fiksClient.hentDigisosSak("sak-id", audit = false) } returns sak
        every { sak.sokerFnr } returns "sakens-eier"
        every { pdlClient.hentPerson(any(), "token") } returns person()
        every { skjermedePersonerClient.erPersonSkjermet("sakens-eier", "token") } returns false
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "soknadDetaljer", "utbetalinger", "saksStatus", "oppgaver", "vedlegg",
            "vilkar", "noekkelinfo", "dokumentasjonkrav", "hendelser",
        ],
    )
    fun `avviser innsending av en annen persons ident`(endepunkt: String) {
        every { pdlClient.hentPerson("sakens-eier", "token") } returns person(Gradering.STRENGT_FORTROLIG)

        mvc.perform(foresporsel(endepunkt, "annen-person")).andExpect(status().isForbidden)

        verify { auditService wasNot called }
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "soknadDetaljer", "utbetalinger", "saksStatus", "oppgaver", "vedlegg",
            "vilkar", "noekkelinfo", "dokumentasjonkrav", "hendelser",
        ],
    )
    fun `sjekker tilgang til eieren uten request body`(endepunkt: String) {
        every { pdlClient.hentPerson("sakens-eier", "token") } returns person(Gradering.FORTROLIG)

        mvc.perform(foresporsel(endepunkt)).andExpect(status().isForbidden)

        verify(exactly = 1) { pdlClient.hentPerson("sakens-eier", "token") }
        verify { auditService wasNot called }
    }

    @Test
    fun `avviser skjermet eier uten å logge oppslag`() {
        every { skjermedePersonerClient.erPersonSkjermet("sakens-eier", "token") } returns true

        mvc.perform(foresporsel("saksStatus")).andExpect(status().isForbidden)

        verify { saksStatusService wasNot called }
        verify { auditService wasNot called }
    }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `returnerer data og logger visning med og uten request body`(medBody: Boolean) {
        every { saksStatusService.hentSaksStatuser(sak) } returns
            listOf(SaksStatusResponse("Sak", null, null, LocalDate.of(2026, 1, 1), null))
        every { auditService.reportToAuditlog("sakens-eier", "/sak-id/saksStatus", HttpMethod.POST, Access.PERMIT) } just runs

        mvc.perform(foresporsel("saksStatus", "sakens-eier".takeIf { medBody })).andExpect(status().isOk)

        verify(exactly = 1) { fiksClient.hentDigisosSak("sak-id", audit = false) }
        verify(exactly = 1) { auditService.reportToAuditlog("sakens-eier", "/sak-id/saksStatus", HttpMethod.POST, Access.PERMIT) }
    }

    @Test
    fun `logger ikke visning for tom respons`() {
        every { saksStatusService.hentSaksStatuser(sak) } returns emptyList()

        mvc.perform(foresporsel("saksStatus")).andExpect(status().isNoContent)

        verify { auditService wasNot called }
    }

    @Test
    fun `returnerer 404 uten oppslagslogg når Fiks ikke finner saken`() {
        every { fiksClient.hentDigisosSak("sak-id", audit = false) } throws FiksNotFoundException("Ikke funnet", null)

        mvc.perform(foresporsel("saksStatus")).andExpect(status().isNotFound)

        verify { auditService wasNot called }
    }

    private fun foresporsel(
        endepunkt: String,
        fnr: String? = null,
    ) = post("/api/sak-id/$endepunkt")
        .header(AUTHORIZATION, "Bearer token")
        .apply { if (fnr != null) contentType(APPLICATION_JSON).content("""{"fnr":"$fnr"}""") }

    private fun person(gradering: Gradering? = null) =
        PdlHentPerson(PdlPerson(listOfNotNull(gradering?.let(::Adressebeskyttelse)), emptyList(), emptyList(), emptyList(), emptyList()))
}

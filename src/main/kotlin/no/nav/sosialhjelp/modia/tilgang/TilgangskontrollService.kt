package no.nav.sosialhjelp.modia.tilgang

import no.nav.sosialhjelp.api.fiks.DigisosSak
import no.nav.sosialhjelp.modia.app.exceptions.ManglendeTilgangException
import no.nav.sosialhjelp.modia.app.exceptions.PdlException
import no.nav.sosialhjelp.modia.digisossak.fiks.FiksClient
import no.nav.sosialhjelp.modia.logging.Access
import no.nav.sosialhjelp.modia.logging.AuditService
import no.nav.sosialhjelp.modia.person.pdl.PdlClient
import no.nav.sosialhjelp.modia.person.pdl.PdlPerson
import no.nav.sosialhjelp.modia.person.pdl.isKode6Or7
import no.nav.sosialhjelp.modia.tilgang.skjermedepersoner.SkjermedePersonerClient
import no.nav.sosialhjelp.modia.utils.IntegrationUtils.BEARER
import org.springframework.http.HttpMethod
import org.springframework.stereotype.Component

@Component
class TilgangskontrollService(
    private val pdlClient: PdlClient,
    private val skjermedePersonerClient: SkjermedePersonerClient,
    private val auditService: AuditService,
    private val fiksClient: FiksClient,
) {
    // Denne audit logger ikke bevisst, da man ikke skal audit logge kall som ikke har gitt tilgang.
    fun hentDigisosSakMedTilgang(
        fiksDigisosId: String,
        token: String,
        sendtFnr: String?,
    ): DigisosSak {
        val sak = fiksClient.hentDigisosSak(fiksDigisosId)
        val eier = sak.sokerFnr
        if (eier.isBlank()) {
            throw ManglendeTilgangException("Saken mangler søkerident.")
        }
        // TODO: Fjern støtte for fødselsnummer i request body når sosialhjelp-modia har sluttet å sende det.
        if (sendtFnr != null && sendtFnr != eier) {
            throw ManglendeTilgangException("Innsendt ident samsvarer ikke med sakens søker.")
        }
        sjekkTilgang(eier, token)
        return sak
    }

    fun loggVisningAvDigisosSak(
        sak: DigisosSak,
        url: String,
    ) = auditService.reportToAuditlog(sak.sokerFnr, url, HttpMethod.POST, Access.PERMIT)

    fun harTilgang(
        brukerIdent: String,
        token: String,
        url: String,
        method: HttpMethod,
    ) {
        try {
            sjekkTilgang(brukerIdent, token)
        } catch (e: ManglendeTilgangException) {
            auditService.reportToAuditlog(brukerIdent, url, method, Access.DENY)
            throw e
        }
    }

    private fun sjekkTilgang(
        brukerIdent: String,
        token: String,
    ) {
        val veilederToken = token.replace(BEARER, "")
        val pdlPerson =
            hentPersonFraPdl(brukerIdent, veilederToken)
                ?: throw ManglendeTilgangException("Person ikke funnet i PDL.")
        if (pdlPerson.isKode6Or7()) {
            throw ManglendeTilgangException("Person har addressebeskyttelse.")
        }
        if (skjermedePersonerClient.erPersonSkjermet(brukerIdent, veilederToken)) {
            throw ManglendeTilgangException("Person er skjermet.")
        }
    }

    private fun hentPersonFraPdl(
        brukerIdent: String,
        veilederToken: String,
    ): PdlPerson? =
        try {
            pdlClient.hentPerson(brukerIdent, veilederToken)?.hentPerson
        } catch (e: PdlException) {
            null
        }
}

package no.nav.sosialhjelp.modia.soknad.saksstatus

import no.nav.sosialhjelp.modia.tilgang.TilgangskontrollService
import no.nav.sosialhjelp.modia.utils.Ident
import org.springframework.http.HttpHeaders.AUTHORIZATION
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api", produces = ["application/json;charset=UTF-8"], consumes = ["application/json;charset=UTF-8"])
class SaksStatusController(
    private val saksStatusService: SaksStatusService,
    private val tilgangskontrollService: TilgangskontrollService,
) {
    @PostMapping("/{fiksDigisosId}/saksStatus")
    fun hentSaksStatuser(
        @PathVariable fiksDigisosId: String,
        @RequestHeader(value = AUTHORIZATION) token: String,
        @RequestBody(required = false) ident: Ident?,
    ): ResponseEntity<List<SaksStatusResponse>> {
        val sak = tilgangskontrollService.hentDigisosSakMedTilgang(fiksDigisosId, token, ident?.fnr)
        val saksStatuser = saksStatusService.hentSaksStatuser(sak)
        if (saksStatuser.isEmpty()) {
            return ResponseEntity(HttpStatus.NO_CONTENT)
        }
        tilgangskontrollService.loggVisningAvDigisosSak(sak, "/$fiksDigisosId/saksStatus")
        return ResponseEntity.ok(saksStatuser)
    }
}

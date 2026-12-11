package no.nav.sosialhjelp.modia.soknad.vilkar

import no.nav.sosialhjelp.modia.tilgang.TilgangskontrollService
import no.nav.sosialhjelp.modia.utils.Ident
import org.springframework.http.HttpHeaders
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
class VilkarController(
    private val vilkarService: VilkarService,
    private val tilgangskontrollService: TilgangskontrollService,
) {
    @PostMapping("/{fiksDigisosId}/vilkar")
    fun hentOppgaver(
        @PathVariable fiksDigisosId: String,
        @RequestHeader(value = HttpHeaders.AUTHORIZATION) token: String,
        @RequestBody(required = false) ident: Ident?,
    ): ResponseEntity<List<VilkarResponse>> {
        val sak = tilgangskontrollService.hentDigisosSakMedTilgang(fiksDigisosId, token, ident?.fnr)
        val vilkar = vilkarService.hentVilkar(sak)
        if (vilkar.isEmpty()) {
            return ResponseEntity(HttpStatus.NO_CONTENT)
        }
        tilgangskontrollService.loggVisningAvDigisosSak(sak, "/$fiksDigisosId/vilkar")
        return ResponseEntity.ok(vilkar)
    }
}

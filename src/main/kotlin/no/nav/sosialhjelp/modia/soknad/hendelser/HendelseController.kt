package no.nav.sosialhjelp.modia.soknad.hendelser

import no.nav.sosialhjelp.modia.tilgang.TilgangskontrollService
import no.nav.sosialhjelp.modia.utils.Ident
import org.springframework.http.HttpHeaders.AUTHORIZATION
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api", produces = ["application/json;charset=UTF-8"], consumes = ["application/json;charset=UTF-8"])
class HendelseController(
    private val hendelseService: HendelseService,
    private val tilgangskontrollService: TilgangskontrollService,
) {
    @PostMapping("/{fiksDigisosId}/hendelser")
    fun hentHendelser(
        @PathVariable fiksDigisosId: String,
        @RequestHeader(value = AUTHORIZATION) token: String,
        @RequestBody(required = false) ident: Ident?,
    ): ResponseEntity<List<HendelseResponse>> {
        val sak = tilgangskontrollService.hentDigisosSakMedTilgang(fiksDigisosId, token, ident?.fnr)
        val hendelser = hendelseService.hentHendelser(sak)
        if (hendelser.isNotEmpty()) {
            tilgangskontrollService.loggVisningAvDigisosSak(sak, "/$fiksDigisosId/hendelser")
        }
        return ResponseEntity.ok(hendelser)
    }
}

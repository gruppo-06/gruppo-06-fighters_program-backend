package it.fightersprogram.catalog.web;

import java.util.List;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import it.fightersprogram.catalog.EffectCardService;
import it.fightersprogram.catalog.EffectCardView;
import it.fightersprogram.catalog.domain.CardImageStorage;
import it.fightersprogram.catalog.domain.CardImageStorage.StoredImage;
import it.fightersprogram.common.error.NotFoundException;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/effect-cards")
@RequiredArgsConstructor
@Tag(name = "Catalog")
public class EffectCardController {

    private final EffectCardService effectCardService;
    private final CardImageStorage storage;

    @GetMapping
    @Operation(summary = "List the effect cards of the advanced mode, by code")
    public List<EffectCardView> list() {
        return effectCardService.findAll();
    }

    @GetMapping("/{code}/image")
    @Operation(summary = "Get the illustration of an effect card, e.g. EF07")
    public ResponseEntity<Resource> image(@PathVariable String code,
            @RequestHeader(name = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch) {
        String fileName = effectCardService.imageFileOf(code)
                .orElseThrow(() -> new NotFoundException("No illustration for effect card: " + code));
        StoredImage image = storage.load(fileName)
                .orElseThrow(() -> new NotFoundException("Illustration file missing for effect card: " + code));
        return ImageResponses.of(image, ifNoneMatch);
    }
}

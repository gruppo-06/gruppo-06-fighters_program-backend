package it.fightersprogram.catalog.web;

import java.util.concurrent.TimeUnit;

import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import it.fightersprogram.catalog.domain.CardImageStorage.StoredImage;

final class ImageResponses {

    private static final CacheControl CACHE = CacheControl.maxAge(1, TimeUnit.DAYS).cachePublic();

    private ImageResponses() {
    }

    static ResponseEntity<Resource> of(StoredImage image, String ifNoneMatch) {
        String etag = "\"" + image.size() + "-" + image.lastModified() + "\"";
        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).cacheControl(CACHE).eTag(etag).build();
        }
        return ResponseEntity.ok()
                .cacheControl(CACHE)
                .eTag(etag)
                .contentType(MediaType.parseMediaType(image.contentType()))
                .body(image.resource());
    }
}

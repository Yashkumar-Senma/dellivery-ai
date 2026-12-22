package com.dellivery.api.dev;

import com.dellivery.tms.TmsClient;
import com.dellivery.tms.dto.NdrPage;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dev/tms")
@Profile("local")
public class TmsDevController {

    private final TmsClient tmsClient;

    public TmsDevController(TmsClient tmsClient) {
        this.tmsClient = tmsClient;
    }

    @GetMapping("/status")
    public ResponseEntity<TmsStatusResponse> status() {
        try {
            NdrPage page = tmsClient.getNdrPage("open", 1, 1, null);
            TmsStatusResponse response = new TmsStatusResponse(
                    "UP", page.total(), page.page(), page.perPage(), page.nextPage());
            return ResponseEntity.ok(response);
        } catch (RuntimeException unavailable) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(TmsStatusResponse.down());
        }
    }
}

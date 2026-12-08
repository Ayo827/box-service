package com.example.boxservice.web;

import com.example.boxservice.service.BoxService;
import com.example.boxservice.web.dto.BatteryResponse;
import com.example.boxservice.web.dto.BoxResponse;
import com.example.boxservice.web.dto.ChangeStateRequest;
import com.example.boxservice.web.dto.CreateBoxRequest;
import com.example.boxservice.web.dto.ItemDto;
import com.example.boxservice.web.dto.LoadItemsRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/boxes")
public class BoxController {

    private final BoxService service;

    public BoxController(BoxService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<BoxResponse> create(@Valid @RequestBody CreateBoxRequest request) {
        BoxResponse box = service.create(request);
        return ResponseEntity.created(URI.create("/api/boxes/" + box.txref())).body(box);
    }

    @GetMapping
    public List<BoxResponse> list(@RequestParam(defaultValue = "false") boolean available) {
        return service.list(available);
    }

    @GetMapping("/{txref}")
    public BoxResponse get(@PathVariable String txref) {
        return service.get(txref);
    }

    @PostMapping("/{txref}/items")
    public BoxResponse load(@PathVariable String txref, @Valid @RequestBody LoadItemsRequest request) {
        return service.load(txref, request.items());
    }

    @GetMapping("/{txref}/items")
    public List<ItemDto> items(@PathVariable String txref) {
        return service.items(txref);
    }

    @GetMapping("/{txref}/battery")
    public BatteryResponse battery(@PathVariable String txref) {
        return service.battery(txref);
    }

    @PatchMapping("/{txref}/state")
    public BoxResponse changeState(@PathVariable String txref, @Valid @RequestBody ChangeStateRequest request) {
        return service.changeState(txref, request.state());
    }
}

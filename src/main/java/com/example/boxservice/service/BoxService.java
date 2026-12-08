package com.example.boxservice.service;

import com.example.boxservice.domain.Box;
import com.example.boxservice.domain.BoxState;
import com.example.boxservice.domain.Item;
import com.example.boxservice.repository.BoxRepository;
import com.example.boxservice.web.dto.BatteryResponse;
import com.example.boxservice.web.dto.BoxResponse;
import com.example.boxservice.web.dto.CreateBoxRequest;
import com.example.boxservice.web.dto.ItemDto;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class BoxService {

    private final BoxRepository boxes;

    public BoxService(BoxRepository boxes) {
        this.boxes = boxes;
    }

    @Transactional
    public BoxResponse create(CreateBoxRequest request) {
        if (boxes.existsByTxref(request.txref())) {
            throw new DuplicateTxrefException(request.txref());
        }
        Box box = new Box(request.txref(), request.weightLimit(), request.batteryCapacity());
        return BoxResponse.from(boxes.save(box));
    }

    public BoxResponse get(String txref) {
        return BoxResponse.from(find(txref));
    }

    public List<BoxResponse> list(boolean availableOnly) {
        // A full box moves to LOADED, so every IDLE or LOADING box still has room
        List<Box> result = availableOnly
                ? boxes.findByStateInAndBatteryCapacityGreaterThanEqualOrderByTxref(
                        List.of(BoxState.IDLE, BoxState.LOADING), Box.MIN_BATTERY_FOR_LOADING)
                : boxes.findAllByOrderByTxref();
        return result.stream().map(BoxResponse::from).toList();
    }

    public List<ItemDto> items(String txref) {
        return find(txref).getItems().stream().map(ItemDto::from).toList();
    }

    public BatteryResponse battery(String txref) {
        Box box = find(txref);
        return new BatteryResponse(box.getTxref(), box.getBatteryCapacity());
    }

    @Transactional
    public BoxResponse load(String txref, List<ItemDto> items) {
        Box box = findForUpdate(txref);
        box.load(items.stream()
                .map(item -> new Item(item.name(), item.weight(), item.code()))
                .toList());
        return BoxResponse.from(box);
    }

    @Transactional
    public BoxResponse changeState(String txref, BoxState target) {
        Box box = findForUpdate(txref);
        box.transitionTo(target);
        return BoxResponse.from(box);
    }

    private Box find(String txref) {
        return boxes.findByTxref(txref).orElseThrow(() -> new BoxNotFoundException(txref));
    }

    private Box findForUpdate(String txref) {
        return boxes.findByTxrefForUpdate(txref).orElseThrow(() -> new BoxNotFoundException(txref));
    }
}

package com.example.boxservice.web.dto;

import com.example.boxservice.domain.Box;
import com.example.boxservice.domain.BoxState;

public record BoxResponse(
        String txref,
        int weightLimit,
        int batteryCapacity,
        BoxState state,
        int loadedWeight,
        int remainingCapacity) {

    public static BoxResponse from(Box box) {
        return new BoxResponse(
                box.getTxref(),
                box.getWeightLimit(),
                box.getBatteryCapacity(),
                box.getState(),
                box.getLoadedWeight(),
                box.getRemainingCapacity());
    }
}

package com.example.boxservice.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class BoxTest {

    private static Item item(int weight) {
        return new Item("item", weight, "CODE_1");
    }

    @Test
    void newBoxIsIdleAndEmpty() {
        Box box = new Box("T1", 500, 100);

        assertThat(box.getState()).isEqualTo(BoxState.IDLE);
        assertThat(box.getItems()).isEmpty();
    }

    @Test
    void partialLoadLeavesBoxLoading() {
        Box box = new Box("T1", 500, 100);

        box.load(List.of(item(200)));

        assertThat(box.getState()).isEqualTo(BoxState.LOADING);
        assertThat(box.getRemainingCapacity()).isEqualTo(300);
    }

    @Test
    void fillingToTheLimitMarksBoxLoaded() {
        Box box = new Box("T1", 500, 100);
        box.load(List.of(item(200)));

        box.load(List.of(item(300)));

        assertThat(box.getState()).isEqualTo(BoxState.LOADED);
    }

    @Test
    void overweightLoadIsRejectedAndChangesNothing() {
        Box box = new Box("T1", 500, 100);
        box.load(List.of(item(400)));

        assertThatThrownBy(() -> box.load(List.of(item(50), item(51))))
                .isInstanceOf(BoxRuleException.WeightLimitExceeded.class);
        assertThat(box.getLoadedWeight()).isEqualTo(400);
    }

    @Test
    void hugeWeightsCannotOverflowPastTheLimit() {
        Box box = new Box("T1", 500, 100);

        assertThatThrownBy(() -> box.load(List.of(item(Integer.MAX_VALUE), item(Integer.MAX_VALUE))))
                .isInstanceOf(BoxRuleException.WeightLimitExceeded.class);
    }

    @Test
    void batteryBelow25CannotEnterLoading() {
        Box box = new Box("T1", 500, 24);

        assertThatThrownBy(() -> box.load(List.of(item(10))))
                .isInstanceOf(BoxRuleException.LowBattery.class);
        assertThatThrownBy(() -> box.transitionTo(BoxState.LOADING))
                .isInstanceOf(BoxRuleException.LowBattery.class);
        assertThat(box.getState()).isEqualTo(BoxState.IDLE);
    }

    @Test
    void batteryOfExactly25CanLoad() {
        Box box = new Box("T1", 500, 25);

        box.load(List.of(item(10)));

        assertThat(box.getState()).isEqualTo(BoxState.LOADING);
    }

    @Test
    void followsTheDeliveryCycleAndEmptiesOnDelivery() {
        Box box = new Box("T1", 500, 100);
        box.load(List.of(item(100)));

        box.transitionTo(BoxState.LOADED);
        box.transitionTo(BoxState.DELIVERING);
        assertThat(box.getItems()).hasSize(1);
        box.transitionTo(BoxState.DELIVERED);
        assertThat(box.getItems()).isEmpty();
        box.transitionTo(BoxState.RETURNING);
        box.transitionTo(BoxState.IDLE);
        assertThat(box.getState()).isEqualTo(BoxState.IDLE);
    }

    @Test
    void rejectsSkippedStatesAndEmptyLoadedBox() {
        Box box = new Box("T1", 500, 100);

        assertThatThrownBy(() -> box.transitionTo(BoxState.DELIVERING))
                .isInstanceOf(BoxRuleException.IllegalState.class);

        box.transitionTo(BoxState.LOADING);
        assertThatThrownBy(() -> box.transitionTo(BoxState.LOADED))
                .isInstanceOf(BoxRuleException.IllegalState.class);
    }
}

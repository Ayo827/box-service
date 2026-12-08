package com.example.boxservice.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A dispatch box. All rules about what a box may do live here, so that no
 * caller can bypass them.
 */
@Entity
@Table(name = "box")
public class Box {

    public static final int MAX_WEIGHT_LIMIT = 500;
    public static final int MIN_BATTERY_FOR_LOADING = 25;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String txref;

    private int weightLimit;

    private int batteryCapacity;

    @Enumerated(EnumType.STRING)
    private BoxState state;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "box_id", nullable = false, updatable = false)
    @OrderBy("id")
    private List<Item> items = new ArrayList<>();

    protected Box() {
        // required by JPA
    }

    public Box(String txref, int weightLimit, int batteryCapacity) {
        this.txref = txref;
        this.weightLimit = weightLimit;
        this.batteryCapacity = batteryCapacity;
        this.state = BoxState.IDLE;
    }

    /**
     * Adds items to the box. Either every item is added or none is. The box is
     * left in LOADING, or in LOADED if it is now exactly full.
     */
    public void load(List<Item> newItems) {
        if (state != BoxState.IDLE && state != BoxState.LOADING) {
            throw new BoxRuleException.IllegalState(
                    "Box %s cannot be loaded while %s".formatted(txref, state));
        }
        requireBatteryForLoading();

        // long, so that very large item weights cannot overflow and pass the check
        long added = newItems.stream().mapToLong(Item::getWeight).sum();
        if (added > getRemainingCapacity()) {
            throw new BoxRuleException.WeightLimitExceeded(
                    "Items weigh %dg but box %s can only take %dg more"
                            .formatted(added, txref, getRemainingCapacity()));
        }

        items.addAll(newItems);
        state = getRemainingCapacity() == 0 ? BoxState.LOADED : BoxState.LOADING;
    }

    public void transitionTo(BoxState target) {
        if (!state.canTransitionTo(target)) {
            throw new BoxRuleException.IllegalState(
                    "Box %s cannot move from %s to %s".formatted(txref, state, target));
        }
        if (target == BoxState.LOADING) {
            requireBatteryForLoading();
        }
        if (target == BoxState.LOADED && items.isEmpty()) {
            throw new BoxRuleException.IllegalState(
                    "Box %s has no items, so it cannot be marked LOADED".formatted(txref));
        }
        // Items leave the box when they are delivered, or when loading is cancelled
        if (target == BoxState.DELIVERED || target == BoxState.IDLE) {
            items.clear();
        }
        state = target;
    }

    private void requireBatteryForLoading() {
        if (batteryCapacity < MIN_BATTERY_FOR_LOADING) {
            throw new BoxRuleException.LowBattery(
                    "Box %s battery is %d%%; at least %d%% is needed for loading"
                            .formatted(txref, batteryCapacity, MIN_BATTERY_FOR_LOADING));
        }
    }

    public int getLoadedWeight() {
        return items.stream().mapToInt(Item::getWeight).sum();
    }

    public int getRemainingCapacity() {
        return weightLimit - getLoadedWeight();
    }

    public String getTxref() {
        return txref;
    }

    public int getWeightLimit() {
        return weightLimit;
    }

    public int getBatteryCapacity() {
        return batteryCapacity;
    }

    public BoxState getState() {
        return state;
    }

    public List<Item> getItems() {
        return Collections.unmodifiableList(items);
    }
}

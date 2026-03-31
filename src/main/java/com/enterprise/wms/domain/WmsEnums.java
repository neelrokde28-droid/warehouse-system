package com.enterprise.wms.domain;

public class WmsEnums {
    public enum LocationType { STORAGE, PICK_FACE, STAGING, RECEIVING, SHIPPING }
    public enum MovementType { RECEIVE, PUTAWAY, PICK, REPLENISH, ADJUSTMENT, SHIP }
    public enum OrderStatus { CREATED, ALLOCATED, PICKED, PACKED, SHIPPED }
    public enum PickingStrategy { SINGLE, BATCH, WAVE }
    public enum PickingTaskStatus { CREATED, IN_PROGRESS, DONE }
    public enum AlertType { LOW_STOCK, EXPIRY, DEAD_STOCK, REPLENISHMENT }
    public enum RoleName { ADMIN, MANAGER, WORKER }
    public enum VelocityClass { FAST, MEDIUM, SLOW }
    public enum WeightClass { LIGHT, MEDIUM, HEAVY }
}

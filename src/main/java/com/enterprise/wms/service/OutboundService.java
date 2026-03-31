package com.enterprise.wms.service;

import com.enterprise.wms.domain.WmsEnums.OrderStatus;
import com.enterprise.wms.domain.WmsEnums.PickingStrategy;
import com.enterprise.wms.domain.WmsEnums.PickingTaskStatus;
import com.enterprise.wms.domain.entity.Inventory;
import com.enterprise.wms.domain.entity.PickingTask;
import com.enterprise.wms.domain.entity.SalesOrder;
import com.enterprise.wms.domain.entity.SalesOrderLine;
import com.enterprise.wms.domain.entity.Warehouse;
import com.enterprise.wms.dto.OrderDtos.CreateOrderRequest;
import com.enterprise.wms.repository.PickingTaskRepository;
import com.enterprise.wms.repository.InventoryRepository;
import com.enterprise.wms.repository.ProductRepository;
import com.enterprise.wms.repository.SalesOrderRepository;
import com.enterprise.wms.repository.SalesOrderLineRepository;
import com.enterprise.wms.repository.WarehouseRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class OutboundService {
    private final SalesOrderRepository salesOrderRepository;
    private final SalesOrderLineRepository salesOrderLineRepository;
    private final PickingTaskRepository pickingTaskRepository;
    private final ProductRepository productRepository;
    private final WarehouseRepository warehouseRepository;
    private final InventoryRepository inventoryRepository;

    public OutboundService(SalesOrderRepository salesOrderRepository,
                           SalesOrderLineRepository salesOrderLineRepository,
                           PickingTaskRepository pickingTaskRepository,
                           ProductRepository productRepository,
                           WarehouseRepository warehouseRepository,
                           InventoryRepository inventoryRepository) {
        this.salesOrderRepository = salesOrderRepository;
        this.salesOrderLineRepository = salesOrderLineRepository;
        this.pickingTaskRepository = pickingTaskRepository;
        this.productRepository = productRepository;
        this.warehouseRepository = warehouseRepository;
        this.inventoryRepository = inventoryRepository;
    }

    @Transactional
    public SalesOrder createOrder(CreateOrderRequest request) {
        Warehouse warehouse = warehouseRepository.findByCode(request.warehouseCode())
                .orElseThrow(() -> new IllegalArgumentException("Warehouse not found"));
        SalesOrder order = new SalesOrder();
        order.setOrderNo(request.orderNo());
        order.setWarehouse(warehouse);
        order.setStatus(OrderStatus.CREATED);
        order.setCreatedAt(LocalDateTime.now());
        SalesOrder saved = salesOrderRepository.save(order);

        for (var line : request.lines()) {
            SalesOrderLine orderLine = new SalesOrderLine();
            orderLine.setOrderRef(saved);
            orderLine.setProduct(productRepository.findBySku(line.sku())
                    .orElseThrow(() -> new IllegalArgumentException("SKU not found: " + line.sku())));
            orderLine.setRequestedQty(line.quantity());
            orderLine.setAllocatedQty(0);
            salesOrderLineRepository.save(orderLine);
        }
        return saved;
    }

    @Transactional
    public PickingTask createPickingTask(Long orderId, PickingStrategy strategy, String workerUsername) {
        SalesOrder order = salesOrderRepository.findById(orderId).orElseThrow();
        allocateFefo(order);
        order.setStatus(OrderStatus.ALLOCATED);
        salesOrderRepository.save(order);

        PickingTask task = new PickingTask();
        task.setOrderRef(order);
        task.setStrategy(strategy);
        task.setWorkerUsername(workerUsername);
        task.setStatus(PickingTaskStatus.CREATED);
        task.setCreatedAt(LocalDateTime.now());
        return pickingTaskRepository.save(task);
    }

    @Transactional
    public List<PickingTask> createWavePickingTasks(String warehouseCode, String waveNo, List<Long> orderIds, String workerUsername) {
        Warehouse warehouse = warehouseRepository.findByCode(warehouseCode)
                .orElseThrow(() -> new IllegalArgumentException("Warehouse not found"));
        List<PickingTask> tasks = new ArrayList<>();
        for (Long orderId : orderIds) {
            SalesOrder order = salesOrderRepository.findById(orderId).orElseThrow();
            if (!order.getWarehouse().getId().equals(warehouse.getId())) {
                throw new IllegalArgumentException("Order " + order.getOrderNo() + " belongs to another warehouse");
            }
            allocateFefo(order);
            order.setStatus(OrderStatus.ALLOCATED);
            salesOrderRepository.save(order);

            PickingTask task = new PickingTask();
            task.setOrderRef(order);
            task.setStrategy(PickingStrategy.WAVE);
            task.setWorkerUsername(workerUsername);
            task.setWaveNo(waveNo);
            task.setStatus(PickingTaskStatus.CREATED);
            task.setCreatedAt(LocalDateTime.now());
            tasks.add(pickingTaskRepository.save(task));
        }
        return tasks;
    }

    @Transactional
    public SalesOrder markShipped(Long orderId) {
        SalesOrder order = salesOrderRepository.findById(orderId).orElseThrow();
        order.setStatus(OrderStatus.SHIPPED);
        return salesOrderRepository.save(order);
    }

    private void allocateFefo(SalesOrder order) {
        List<SalesOrderLine> lines = salesOrderLineRepository.findByOrderRef(order);
        for (SalesOrderLine line : lines) {
            int toAllocate = line.getRequestedQty();
            int allocated = 0;
            List<Inventory> pools = inventoryRepository.findByProductAndWarehouseAndQuantityGreaterThan(
                    line.getProduct(), order.getWarehouse(), 0);
            pools.sort(Comparator.comparing(
                    inv -> inv.getLotBatch() == null || inv.getLotBatch().getExpiryDate() == null
                            ? LocalDate.MAX
                            : inv.getLotBatch().getExpiryDate()));

            for (Inventory inv : pools) {
                int available = (inv.getQuantity() == null ? 0 : inv.getQuantity()) - (inv.getReservedQty() == null ? 0 : inv.getReservedQty());
                if (available <= 0 || toAllocate <= 0) {
                    continue;
                }
                int pick = Math.min(available, toAllocate);
                inv.setReservedQty((inv.getReservedQty() == null ? 0 : inv.getReservedQty()) + pick);
                inventoryRepository.save(inv);
                allocated += pick;
                toAllocate -= pick;
            }
            line.setAllocatedQty(allocated);
            salesOrderLineRepository.save(line);
            if (allocated < line.getRequestedQty()) {
                throw new IllegalStateException("Insufficient FEFO inventory for SKU " + line.getProduct().getSku());
            }
        }
    }
}

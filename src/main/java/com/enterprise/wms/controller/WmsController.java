package com.enterprise.wms.controller;

import com.enterprise.wms.domain.WmsEnums.PickingStrategy;
import com.enterprise.wms.domain.entity.Alert;
import com.enterprise.wms.domain.entity.AuditLog;
import com.enterprise.wms.domain.entity.Inventory;
import com.enterprise.wms.domain.entity.Location;
import com.enterprise.wms.domain.entity.PickingTask;
import com.enterprise.wms.dto.InboundDtos.GoodsReceiptRequest;
import com.enterprise.wms.dto.LlmDtos.ActionCommand;
import com.enterprise.wms.dto.LlmDtos.NaturalLanguageQuery;
import com.enterprise.wms.dto.OrderDtos.CreateOrderRequest;
import com.enterprise.wms.dto.OrderDtos.WavePlanRequest;
import com.enterprise.wms.dto.OutboundDtos.CreatePickingTaskRequest;
import com.enterprise.wms.service.*;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/wms")
public class WmsController {
    private final InboundService inboundService;
    private final PutawayService putawayService;
    private final OutboundService outboundService;
    private final InventoryService inventoryService;
    private final AnalyticsService analyticsService;
    private final AuditService auditService;
    private final OpenAiActionService openAiActionService;
    private final VoiceService voiceService;

    public WmsController(InboundService inboundService,
                         PutawayService putawayService,
                         OutboundService outboundService,
                         InventoryService inventoryService,
                         AnalyticsService analyticsService,
                         AuditService auditService,
                         OpenAiActionService openAiActionService,
                         VoiceService voiceService) {
        this.inboundService = inboundService;
        this.putawayService = putawayService;
        this.outboundService = outboundService;
        this.inventoryService = inventoryService;
        this.analyticsService = analyticsService;
        this.auditService = auditService;
        this.openAiActionService = openAiActionService;
        this.voiceService = voiceService;
    }

    @PostMapping("/inbound/grn")
    public Inventory receive(@RequestBody GoodsReceiptRequest request) {
        return inboundService.receiveGoods(request);
    }

    @GetMapping("/putaway/suggest/{warehouseCode}")
    public Location suggest(@PathVariable String warehouseCode) {
        return putawayService.suggestStorageLocation(warehouseCode);
    }

    @GetMapping("/putaway/suggest/{warehouseCode}/{productId}")
    public Location suggestForProduct(@PathVariable String warehouseCode, @PathVariable Long productId) {
        return putawayService.suggestStorageLocation(warehouseCode, productId);
    }

    @PostMapping("/outbound/order")
    public Map<String, Object> createOrder(@RequestBody CreateOrderRequest request) {
        return Map.of("order", outboundService.createOrder(request));
    }

    @PostMapping("/outbound/picking-task")
    public PickingTask createPickingTask(@RequestBody CreatePickingTaskRequest request) {
        return outboundService.createPickingTask(
                request.orderId(),
                PickingStrategy.valueOf(request.strategy().toUpperCase()),
                request.workerUsername()
        );
    }

    @PostMapping("/outbound/wave-plan")
    public List<PickingTask> createWave(@RequestBody WavePlanRequest request) {
        return outboundService.createWavePickingTasks(
                request.warehouseCode(), request.waveNo(), request.orderIds(), request.workerUsername());
    }

    @PostMapping("/outbound/ship/{orderId}")
    public Map<String, Object> ship(@PathVariable Long orderId) {
        return Map.of("order", outboundService.markShipped(orderId));
    }

    @GetMapping("/inventory/stock")
    public List<Inventory> stock() {
        return inventoryService.realTimeStock();
    }

    @GetMapping("/inventory/movements")
    public List<com.enterprise.wms.domain.entity.MovementHistory> movements() {
        return inventoryService.movementHistory();
    }

    @PostMapping("/inventory/cycle-count/{inventoryId}")
    public Inventory cycleCount(@PathVariable Long inventoryId, @RequestBody Map<String, String> body) {
        return inventoryService.cycleCountAdjust(
                inventoryId,
                Integer.parseInt(body.get("actualQty")),
                body.getOrDefault("performedBy", "system"));
    }

    @PostMapping("/analytics/run-rules")
    public List<Alert> runRules() {
        return analyticsService.runRuleEngine();
    }

    @GetMapping("/analytics/replenishment")
    public List<Alert> replenishment() {
        return inventoryService.replenishmentAlerts();
    }

    @GetMapping("/analytics/movement-classification")
    public Map<String, List<String>> movementClassification() {
        return inventoryService.fastSlowDeadStock();
    }

    @GetMapping("/audit/logs")
    public List<AuditLog> auditLogs() {
        return auditService.allLogs();
    }

    @PostMapping("/llm/parse-action")
    public ActionCommand parse(@RequestBody NaturalLanguageQuery query) {
        return openAiActionService.parseAction(query.text());
    }

    @PostMapping("/voice/query")
    public ActionCommand voiceQuery(@RequestBody byte[] audio) {
        String text = voiceService.speechToText(audio);
        return openAiActionService.parseAction(text);
    }

    @PostMapping("/voice/respond")
    public ResponseEntity<byte[]> tts(@RequestBody Map<String, String> payload) {
        String format = payload.get("format");
        byte[] data = voiceService.textToSpeech(payload.getOrDefault("text", "No response"), format);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, voiceService.ttsContentType(format))
                .body(data);
    }
}

@Controller
class WmsUiController {
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private final InventoryService inventoryService;

    WmsUiController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping("/")
    public String root() {
        return "redirect:/login";
    }

    @GetMapping("/login")
    public String login(Model model) {
        model.addAttribute("title", "Enterprise WMS Login");
        model.addAttribute("appName", "Enterprise WMS");
        model.addAttribute("demoUsername", "admin");
        model.addAttribute("demoPassword", "admin123");
        return "login";
    }

    @GetMapping("/app")
    public String home(Model model) {
        List<Inventory> stock = inventoryService.realTimeStock();
        List<com.enterprise.wms.domain.entity.MovementHistory> movements = inventoryService.movementHistory();

        model.addAttribute("title", "Enterprise WMS");
        model.addAttribute("modules", List.of("Dashboard", "Inventory", "AI Insights", "Voice", "Reports"));
        model.addAttribute("warehouses", stock.stream()
                .map(item -> item.getWarehouse() != null ? safe(item.getWarehouse().getCode(), "UNASSIGNED") : "UNASSIGNED")
                .distinct()
                .sorted()
                .toList());
        model.addAttribute("inventoryData", stock.stream().map(this::toInventoryRow).toList());
        model.addAttribute("movementData", movements.stream()
                .sorted(Comparator.comparing(com.enterprise.wms.domain.entity.MovementHistory::getEventTime,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(12)
                .map(this::toMovementRow)
                .toList());
        return "dashboard";
    }

    private Map<String, Object> toInventoryRow(Inventory item) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", item.getProduct() != null ? safe(item.getProduct().getBarcode(), "N/A") : "N/A");
        row.put("sku", item.getProduct() != null ? safe(item.getProduct().getSku(), "N/A") : "N/A");
        row.put("name", item.getProduct() != null ? safe(item.getProduct().getName(), "Unnamed Item") : "Unnamed Item");
        row.put("qty", item.getQuantity() != null ? item.getQuantity() : 0);
        row.put("min", item.getProduct() != null && item.getProduct().getReorderLevel() != null ? item.getProduct().getReorderLevel() : 10);
        row.put("warehouse", item.getWarehouse() != null ? safe(item.getWarehouse().getCode(), "UNASSIGNED") : "UNASSIGNED");
        row.put("zone", item.getLocation() != null ? safe(item.getLocation().getZone(), "NA") : "NA");
        row.put("location", formatLocation(item.getLocation()));
        row.put("expiry", item.getLotBatch() != null && item.getLotBatch().getExpiryDate() != null
                ? item.getLotBatch().getExpiryDate().toString()
                : LocalDate.now().plusDays(90).toString());
        row.put("category", item.getProduct() != null && item.getProduct().getVelocityClass() != null
                ? item.getProduct().getVelocityClass().name()
                : "STANDARD");
        return row;
    }

    private Map<String, Object> toMovementRow(com.enterprise.wms.domain.entity.MovementHistory movement) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("time", movement.getEventTime() != null ? movement.getEventTime().format(TIME_FORMATTER) : "--:--");
        row.put("type", movement.getMovementType() != null ? movement.getMovementType().name() : "INFO");
        row.put("product", movement.getProduct() != null ? safe(movement.getProduct().getName(), "Unknown Item") : "Unknown Item");
        row.put("qty", movement.getQuantity() != null ? movement.getQuantity() : 0);
        row.put("user", safe(movement.getPerformedBy(), "system"));
        return row;
    }

    private String formatLocation(Location location) {
        if (location == null) {
            return "NA-R0-S0-B0";
        }
        return "%s-%s-%s-%s".formatted(
                safe(location.getZone(), "NA"),
                safe(location.getRack(), "R0"),
                safe(location.getShelf(), "S0"),
                safe(location.getBin(), "B0")
        );
    }

    private static String safe(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}

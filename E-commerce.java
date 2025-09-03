// ===== CONFIGURAÇÃO RABBITMQ COMPLETA =====

package com.example.warehouse.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableRabbit
public class RabbitConfig {
    
    @Bean
    public TopicExchange productExchange() {
        return new TopicExchange("product.exchange");
    }
    
    @Bean
    public TopicExchange orderExchange() {
        return new TopicExchange("order.exchange");
    }
    
    @Bean
    public Queue stockQueue() {
        return QueueBuilder.durable("stock.queue").build();
    }
    
    @Bean
    public Queue orderQueue() {
        return QueueBuilder.durable("order.queue").build();
    }
    
    @Bean
    public Binding stockBinding() {
        return BindingBuilder
                .bind(stockQueue())
                .to(productExchange())
                .with("stock.update");
    }
    
    @Bean
    public Binding orderBinding() {
        return BindingBuilder
                .bind(orderQueue())
                .to(orderExchange())
                .with("order.created");
    }
    
    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(new Jackson2JsonMessageConverter());
        return template;
    }
}

// ===== ENTIDADE PRODUTO (WAREHOUSE) =====

package com.example.warehouse.entity;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import javax.persistence.*;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "products")
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @NotBlank
    private String name;
    
    private String description;
    
    @NotNull
    @DecimalMin("0.01")
    private BigDecimal price;
    
    @NotNull
    @PositiveOrZero
    private Integer stockQuantity;
    
    private String category;
    
    @CreationTimestamp
    private LocalDateTime createdAt;
    
    @UpdateTimestamp
    private LocalDateTime updatedAt;
    
    // Constructors
    public Product() {}
    
    public Product(String name, String description, BigDecimal price, Integer stockQuantity, String category) {
        this.name = name;
        this.description = description;
        this.price = price;
        this.stockQuantity = stockQuantity;
        this.category = category;
    }
    
    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    
    public Integer getStockQuantity() { return stockQuantity; }
    public void setStockQuantity(Integer stockQuantity) { this.stockQuantity = stockQuantity; }
    
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}

// ===== REPOSITORY PRODUTO =====

package com.example.warehouse.repository;

import com.example.warehouse.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProductRepository extends JpaRepository<Product, Long> {
    List<Product> findByStockQuantityGreaterThan(Integer quantity);
    List<Product> findByCategory(String category);
    Optional<Product> findByName(String name);
}

// ===== SERVICE PRODUTO CORRIGIDO =====

package com.example.warehouse.service;

import com.example.warehouse.entity.Product;
import com.example.warehouse.exception.ProductNotFoundException;
import com.example.warehouse.producer.ProductProducer;
import com.example.warehouse.repository.ProductRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class ProductService {
    
    @Autowired
    private ProductRepository productRepository;
    
    @Autowired
    private ProductProducer productProducer;
    
    public Product createProduct(Product product) {
        Product savedProduct = productRepository.save(product);
        productProducer.sendProductCreated(savedProduct);
        return savedProduct;
    }
    
    public Product updateStock(Long productId, Integer quantity) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ProductNotFoundException("Produto não encontrado"));
        
        product.setStockQuantity(quantity);
        Product updatedProduct = productRepository.save(product);
        
        productProducer.sendStockUpdate(updatedProduct);
        return updatedProduct;
    }
    
    public List<Product> findAvailableProducts() {
        return productRepository.findByStockQuantityGreaterThan(0);
    }
    
    // MÉTODO ADICIONADO
    public Optional<Product> findById(Long id) {
        return productRepository.findById(id);
    }
    
    public List<Product> findAll() {
        return productRepository.findAll();
    }
}

// ===== PRODUCER PRODUTO =====

package com.example.warehouse.producer;

import com.example.warehouse.entity.Product;
import com.example.warehouse.message.ProductMessage;
import com.example.warehouse.message.StockMessage;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class ProductProducer {
    
    @Autowired
    private RabbitTemplate rabbitTemplate;
    
    private static final String EXCHANGE = "product.exchange";
    
    public void sendProductCreated(Product product) {
        ProductMessage message = new ProductMessage(
            product.getId(),
            product.getName(),
            product.getPrice(),
            product.getStockQuantity(),
            "PRODUCT_CREATED"
        );
        
        rabbitTemplate.convertAndSend(EXCHANGE, "product.created", message);
    }
    
    public void sendStockUpdate(Product product) {
        StockMessage message = new StockMessage(
            product.getId(),
            product.getStockQuantity(),
            "STOCK_UPDATED"
        );
        
        rabbitTemplate.convertAndSend(EXCHANGE, "stock.update", message);
    }
}

// ===== CONTROLLER PRODUTO =====

package com.example.warehouse.controller;

import com.example.warehouse.dto.StockUpdateRequest;
import com.example.warehouse.entity.Product;
import com.example.warehouse.service.ProductService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/products")
@CrossOrigin(origins = "*")
public class ProductController {
    
    @Autowired
    private ProductService productService;
    
    @GetMapping
    public ResponseEntity<List<Product>> getAllProducts() {
        return ResponseEntity.ok(productService.findAll());
    }
    
    @GetMapping("/available")
    public ResponseEntity<List<Product>> getAvailableProducts() {
        return ResponseEntity.ok(productService.findAvailableProducts());
    }
    
    @PostMapping
    public ResponseEntity<Product> createProduct(@RequestBody @Valid Product product) {
        Product created = productService.createProduct(product);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
    
    @PutMapping("/{id}/stock")
    public ResponseEntity<Product> updateStock(
            @PathVariable Long id, 
            @RequestBody @Valid StockUpdateRequest request) {
        Product updated = productService.updateStock(id, request.getQuantity());
        return ResponseEntity.ok(updated);
    }
    
    @GetMapping("/{id}")
    public ResponseEntity<Product> getProductById(@PathVariable Long id) {
        return productService.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}

// ===== ENTIDADES ORDER (STOREFRONT) =====

package com.example.storefront.entity;

import com.example.storefront.enums.OrderStatus;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.DecimalMin;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
public class Order {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @NotBlank
    @Email
    private String customerEmail;
    
    @NotNull
    @DecimalMin("0.01")
    private BigDecimal totalAmount;
    
    @Enumerated(EnumType.STRING)
    private OrderStatus status;
    
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<OrderItem> items = new ArrayList<>();
    
    @CreationTimestamp
    private LocalDateTime createdAt;
    
    // Constructors
    public Order() {}
    
    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    
    public String getCustomerEmail() { return customerEmail; }
    public void setCustomerEmail(String customerEmail) { this.customerEmail = customerEmail; }
    
    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }
    
    public OrderStatus getStatus() { return status; }
    public void setStatus(OrderStatus status) { this.status = status; }
    
    public List<OrderItem> getItems() { return items; }
    public void setItems(List<OrderItem> items) { this.items = items; }
    
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}

@Entity
@Table(name = "order_items")
public class OrderItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @ManyToOne
    @JoinColumn(name = "order_id")
    private Order order;
    
    @NotNull
    private Long productId;
    
    @NotBlank
    private String productName;
    
    @NotNull
    @DecimalMin("0.01")
    private BigDecimal unitPrice;
    
    @NotNull
    private Integer quantity;
    
    // Constructors
    public OrderItem() {}
    
    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    
    public Order getOrder() { return order; }
    public void setOrder(Order order) { this.order = order; }
    
    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }
    
    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }
    
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
    
    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer quantity) { this.quantity = quantity; }
}

// ===== ENUM ORDER STATUS =====

package com.example.storefront.enums;

public enum OrderStatus {
    PENDING,
    CONFIRMED,
    PROCESSING,
    SHIPPED,
    DELIVERED,
    CANCELLED
}

// ===== REPOSITORY ORDER =====

package com.example.storefront.repository;

import com.example.storefront.entity.Order;
import com.example.storefront.enums.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {
    List<Order> findByCustomerEmail(String email);
    List<Order> findByStatus(OrderStatus status);
    List<Order> findByCreatedAtBetween(LocalDateTime start, LocalDateTime end);
}

// ===== SERVICE ORDER =====

package com.example.storefront.service;

import com.example.storefront.dto.CreateOrderRequest;
import com.example.storefront.dto.OrderItemRequest;
import com.example.storefront.entity.Order;
import com.example.storefront.entity.OrderItem;
import com.example.storefront.enums.OrderStatus;
import com.example.storefront.exception.OrderNotFoundException;
import com.example.storefront.producer.OrderProducer;
import com.example.storefront.repository.OrderRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@Transactional
public class OrderService {
    
    @Autowired
    private OrderRepository orderRepository;
    
    @Autowired
    private OrderProducer orderProducer;
    
    public Order createOrder(CreateOrderRequest request) {
        Order order = new Order();
        order.setCustomerEmail(request.getCustomerEmail());
        order.setStatus(OrderStatus.PENDING);
        
        BigDecimal total = BigDecimal.ZERO;
        
        for (OrderItemRequest itemRequest : request.getItems()) {
            OrderItem item = new OrderItem();
            item.setOrder(order);
            item.setProductId(itemRequest.getProductId());
            item.setProductName(itemRequest.getProductName());
            item.setUnitPrice(itemRequest.getUnitPrice());
            item.setQuantity(itemRequest.getQuantity());
            
            BigDecimal itemTotal = itemRequest.getUnitPrice()
                    .multiply(BigDecimal.valueOf(itemRequest.getQuantity()));
            total = total.add(itemTotal);
            
            order.getItems().add(item);
        }
        
        order.setTotalAmount(total);
        Order savedOrder = orderRepository.save(order);
        
        orderProducer.sendOrderCreated(savedOrder);
        return savedOrder;
    }
    
    public Order updateOrderStatus(Long orderId, OrderStatus status) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException("Pedido não encontrado"));
        
        order.setStatus(status);
        Order updatedOrder = orderRepository.save(order);
        
        orderProducer.sendOrderStatusUpdate(updatedOrder);
        return updatedOrder;
    }
    
    public List<Order> findAll() {
        return orderRepository.findAll();
    }
    
    public List<Order> findByCustomerEmail(String email) {
        return orderRepository.findByCustomerEmail(email);
    }
}

// ===== CONTROLLER ORDER =====

package com.example.storefront.controller;

import com.example.storefront.dto.CreateOrderRequest;
import com.example.storefront.entity.Order;
import com.example.storefront.enums.OrderStatus;
import com.example.storefront.service.OrderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/orders")
@CrossOrigin(origins = "*")
public class OrderController {
    
    @Autowired
    private OrderService orderService;
    
    @GetMapping
    public ResponseEntity<List<Order>> getAllOrders() {
        return ResponseEntity.ok(orderService.findAll());
    }
    
    @PostMapping
    public ResponseEntity<Order> createOrder(@RequestBody @Valid CreateOrderRequest request) {
        Order created = orderService.createOrder(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
    
    @PutMapping("/{id}/status")
    public ResponseEntity<Order> updateOrderStatus(
            @PathVariable Long id, 
            @RequestParam OrderStatus status) {
        Order updated = orderService.updateOrderStatus(id, status);
        return ResponseEntity.ok(updated);
    }
    
    @GetMapping("/customer/{email}")
    public ResponseEntity<List<Order>> getOrdersByCustomer(@PathVariable String email) {
        return ResponseEntity.ok(orderService.findByCustomerEmail(email));
    }
}

// ===== CLASSES DE MENSAGEM =====

package com.example.common.message;

import java.math.BigDecimal;

public class ProductMessage {
    private Long id;
    private String name;
    private BigDecimal price;
    private Integer stockQuantity;
    private String eventType;
    
    public ProductMessage() {}
    
    public ProductMessage(Long id, String name, BigDecimal price, Integer stockQuantity, String eventType) {
        this.id = id;
        this.name = name;
        this.price = price;
        this.stockQuantity = stockQuantity;
        this.eventType = eventType;
    }
    
    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public Integer getStockQuantity() { return stockQuantity; }
    public void setStockQuantity(Integer stockQuantity) { this.stockQuantity = stockQuantity; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
}

public class StockMessage {
    private Long productId;
    private Integer quantity;
    private String eventType;
    
    public StockMessage() {}
    
    public StockMessage(Long productId, Integer quantity, String eventType) {
        this.productId = productId;
        this.quantity = quantity;
        this.eventType = eventType;
    }
    
    // Getters and Setters
    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }
    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer quantity) { this.quantity = quantity; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
}

public class OrderMessage {
    private Long id;
    private String customerEmail;
    private BigDecimal totalAmount;
    private String status;
    private String eventType;
    
    public OrderMessage() {}
    
    public OrderMessage(Long id, String customerEmail, BigDecimal totalAmount, String status, String eventType) {
        this.id = id;
        this.customerEmail = customerEmail;
        this.totalAmount = totalAmount;
        this.status = status;
        this.eventType = eventType;
    }
    
    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCustomerEmail() { return customerEmail; }
    public void setCustomerEmail(String customerEmail) { this.customerEmail = customerEmail; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
}

// ===== DTOs =====

package com.example.warehouse.dto;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;

public class StockUpdateRequest {
    @NotNull
    @Positive
    private Integer quantity;
    
    public StockUpdateRequest() {}
    
    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer quantity) { this.quantity = quantity; }
}

package com.example.storefront.dto;

import javax.validation.Valid;
import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import java.util.ArrayList;
import java.util.List;

public class CreateOrderRequest {
    @NotBlank
    @Email
    private String customerEmail;
    
    @NotEmpty
    @Valid
    private List<OrderItemRequest> items = new ArrayList<>();
    
    public CreateOrderRequest() {}
    
    public String getCustomerEmail() { return customerEmail; }
    public void setCustomerEmail(String customerEmail) { this.customerEmail = customerEmail; }
    public List<OrderItemRequest> getItems() { return items; }
    public void setItems(List<OrderItemRequest> items) { this.items = items; }
}

public class OrderItemRequest {
    @NotNull
    private Long productId;
    
    @NotBlank
    private String productName;
    
    @NotNull
    @DecimalMin("0.01")
    private BigDecimal unitPrice;
    
    @NotNull
    @Positive
    private Integer quantity;
    
    public OrderItemRequest() {}
    
    // Getters and Setters
    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }
    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer quantity) { this.quantity = quantity; }
}

// ===== CONSUMER (STOREFRONT) =====

package com.example.storefront.consumer;

import com.example.common.message.StockMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class ProductConsumer {
    
    private static final Logger logger = LoggerFactory.getLogger(ProductConsumer.class);
    
    @RabbitListener(queues = "stock.queue")
    public void handleStockUpdate(StockMessage message) {
        logger.info("Recebida atualização de estoque para produto {}: {} unidades", 
                   message.getProductId(), message.getQuantity());
        
        processStockUpdate(message);
    }
    
    private void processStockUpdate(StockMessage message) {
        if (message.getQuantity() == 0) {
            logger.warn("Produto {} está fora de estoque!", message.getProductId());
        } else {
            logger.info("Produto {} disponível com {} unidades", 
                       message.getProductId(), message.getQuantity());
        }
    }
}

// ===== PRODUCER ORDER (STOREFRONT) =====

package com.example.storefront.producer;

import com.example.common.message.OrderMessage;
import com.example.storefront.entity.Order;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class OrderProducer {
    
    @Autowired
    private RabbitTemplate rabbitTemplate;
    
    private static final String EXCHANGE = "order.exchange";
    
    public void sendOrderCreated(Order order) {
        OrderMessage message = new OrderMessage(
            order.getId(),
            order.getCustomerEmail(),
            order.getTotalAmount(),
            order.getStatus().name(),
            "ORDER_CREATED"
        );
        
        rabbitTemplate.convertAndSend(EXCHANGE, "order.created", message);
    }
    
    public void sendOrderStatusUpdate(Order order) {
        OrderMessage message = new OrderMessage(
            order.getId(),
            order.getCustomerEmail(),
            order.getTotalAmount(),
            order.getStatus().name(),
            "ORDER_STATUS_UPDATED"
        );
        
        rabbitTemplate.convertAndSend(EXCHANGE, "order.status.updated", message);
    }
}

// ===== EXCEPTIONS =====

package com.example.warehouse.exception;

public class ProductNotFoundException extends RuntimeException {
    public ProductNotFoundException(String message) {
        super(message);
    }
}

package com.example.storefront.exception;

public class OrderNotFoundException extends RuntimeException {
    public OrderNotFoundException(String message) {
        super(message);
    }
}
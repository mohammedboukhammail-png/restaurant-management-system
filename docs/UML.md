# UML diagrams

All diagrams are written in [Mermaid](https://mermaid.js.org/), which GitHub renders directly in this file.

1. [Layered architecture](#1-layered-architecture)
2. [Domain model](#2-domain-model)
3. [Order service before and after refactoring](#3-order-service-before-and-after-refactoring)
4. [Order lifecycle (state diagram)](#4-order-lifecycle-state-diagram)
5. [Creating an order (sequence diagram)](#5-creating-an-order-sequence-diagram)
6. [Deployment](#6-deployment)

---

## 1. Layered architecture

Each layer only depends on the layer below it. Controllers never touch repositories directly.

```mermaid
flowchart TB
    subgraph Presentation
        MVC["MVC controllers<br/>(Thymeleaf pages)"]
        API["REST controllers<br/>/api/v1/**"]
        WS["WebSocket / STOMP<br/>kitchen display"]
    end
    subgraph Application
        SVC["Service interfaces<br/>OrderService, MenuItemService, ..."]
        IMPL["Service implementations<br/>service/impl"]
        SUP["Collaborators<br/>IngredientStockManager<br/>OrderTotalCalculator / TaxPolicy<br/>OrderSearchCriteria"]
    end
    subgraph Persistence
        REPO["Spring Data JPA repositories"]
        DB[("MySQL 8<br/>(H2 in tests)")]
    end
    MVC --> SVC
    API --> SVC
    SVC -.implemented by.-> IMPL
    IMPL --> SUP
    IMPL --> REPO
    SUP --> REPO
    IMPL --> WS
    REPO --> DB
```

## 2. Domain model

```mermaid
classDiagram
    direction LR
    class BaseEntity {
        <<abstract>>
        Long id
        LocalDateTime createdAt
        LocalDateTime updatedAt
    }
    class User {
        String username
        String email
        Role role
    }
    class RestaurantTable {
        Integer tableNumber
        int capacity
        TableStatus status
    }
    class Order {
        OrderStatus status
        OrderType orderType
        BigDecimal totalAmount
    }
    class OrderItem {
        Integer quantity
        BigDecimal unitPrice
        OrderItemStatus status
        getLineTotal() BigDecimal
    }
    class MenuItem {
        String name
        BigDecimal price
        Boolean isAvailable
    }
    class Category
    class MenuItemIngredient {
        BigDecimal quantity
    }
    class InventoryItem {
        String name
        BigDecimal currentStock
        BigDecimal minimumStock
    }
    class Payment {
        BigDecimal amount
        PaymentMethod paymentMethod
        PaymentStatus status
    }
    class Reservation {
        LocalDateTime reservedDate
        int partySize
        ReservationStatus status
    }
    class AuditLog

    BaseEntity <|-- User
    BaseEntity <|-- Order
    BaseEntity <|-- OrderItem
    BaseEntity <|-- MenuItem
    BaseEntity <|-- InventoryItem
    BaseEntity <|-- RestaurantTable
    BaseEntity <|-- Reservation
    BaseEntity <|-- Payment

    Order "*" --> "0..1" RestaurantTable : table
    Order "*" --> "1" User : waiter
    Order "1" *-- "*" OrderItem : items
    Order "1" -- "0..1" Payment
    OrderItem "*" --> "1" MenuItem
    MenuItem "*" --> "1" Category
    MenuItem "1" *-- "*" MenuItemIngredient : recipe
    MenuItemIngredient "*" --> "1" InventoryItem
    Reservation "*" --> "1" User : customer
    Reservation "*" --> "0..1" RestaurantTable
    AuditLog "*" --> "0..1" User : changedBy
```

## 3. Order service before and after refactoring

**Before**: one class held the state machine, the stock logic, the tax rule, the filters and the pagination.

```mermaid
classDiagram
    class OrderServiceImpl_before {
        -BigDecimal TAX_RATE = 0.10
        -Set ACTIVE_STATUSES (unused)
        -InventoryItemRepository inventoryRepository
        -MenuItemIngredientRepository ingredientRepository
        +createOrder() 60 lines
        +addItemToOrder() duplicates createOrder
        +findAll() inline filters + paging
        -deductInventory()
        -restoreInventoryForItem() duplicates deductInventory
        -validateTransition() big switch
        -isAfterConfirmed()
        -recalculateTotal() hard-coded tax
    }
```

**After**: each responsibility has its own class, and the service depends on abstractions it receives by injection.

```mermaid
classDiagram
    direction LR
    class OrderService {
        <<interface>>
    }
    class OrderServiceImpl {
        +createOrder()
        +updateOrderStatus()
        +addItemToOrder()
        +removeItemFromOrder()
        +findAll()
        -addLine()
        -findUsableTable()
    }
    class OrderStatus {
        <<enumeration>>
        PENDING
        CONFIRMED
        PREPARING
        READY
        SERVED
        CANCELLED
        COMPLETED
        +allowedNextStatuses() Set
        +canTransitionTo(OrderStatus) boolean
        +isTerminal() boolean
        +isEditable() boolean
        +isAcceptedByKitchen() boolean
    }
    class IngredientStockManager {
        +consume(MenuItem, int)
        +release(MenuItem, int)
    }
    class TaxPolicy {
        <<interface>>
        +taxOn(BigDecimal) BigDecimal
        +subtotalOf(BigDecimal) BigDecimal
    }
    class PercentageTaxPolicy {
        +STANDARD$
        -BigDecimal rate
    }
    class OrderTotalCalculator {
        +subtotal(items) BigDecimal
        +total(items) BigDecimal
    }
    class OrderSearchCriteria {
        <<record>>
        +test(Order) boolean
    }
    class PageUtils {
        +paginate(List, Pageable)$ Page
    }

    OrderService <|.. OrderServiceImpl
    OrderServiceImpl ..> OrderStatus : asks
    OrderServiceImpl --> IngredientStockManager
    OrderServiceImpl --> OrderTotalCalculator
    OrderServiceImpl ..> OrderSearchCriteria
    OrderServiceImpl ..> PageUtils
    OrderTotalCalculator --> TaxPolicy
    TaxPolicy <|.. PercentageTaxPolicy
```

## 4. Order lifecycle (state diagram)

These are exactly the rules returned by `OrderStatus.allowedNextStatuses()`.

```mermaid
stateDiagram-v2
    [*] --> PENDING : order created
    PENDING --> CONFIRMED
    CONFIRMED --> PREPARING
    PREPARING --> READY
    READY --> SERVED
    SERVED --> COMPLETED : paid, table freed
    PENDING --> CANCELLED
    CONFIRMED --> CANCELLED : stock released
    PREPARING --> CANCELLED : stock released
    READY --> CANCELLED : stock released
    SERVED --> CANCELLED : stock released
    COMPLETED --> [*]
    CANCELLED --> [*]

    note right of CONFIRMED
        Items can be added or removed
        only in PENDING and CONFIRMED
        (OrderStatus.isEditable)
    end note
```

## 5. Creating an order (sequence diagram)

```mermaid
sequenceDiagram
    actor Waiter
    participant API as OrderApiController
    participant S as OrderServiceImpl
    participant Stock as IngredientStockManager
    participant Calc as OrderTotalCalculator
    participant Repo as Repositories
    participant WS as WebSocketEventPublisher

    Waiter->>API: POST /api/v1/orders
    API->>S: createOrder(request, waiterId)
    S->>Repo: find table + waiter
    S->>Repo: save order shell (PENDING)
    loop each requested item
        S->>Repo: find menu item (must be available)
        S->>Stock: consume(menuItem, quantity)
        Stock->>Repo: check all ingredients, then save stock
        S->>Repo: save OrderItem
    end
    S->>Repo: table -> OCCUPIED
    S->>Calc: total(items)
    Calc-->>S: subtotal + tax
    S->>Repo: save order with total
    S->>WS: publishNewOrder(order)
    S-->>API: OrderResponse
    API-->>Waiter: 201 Created
```

## 6. Deployment

```mermaid
flowchart LR
    Dev([git push]) --> GH[GitHub Actions CI]
    GH -->|mvn package + tests<br/>MySQL service| Tests{{Unit tests + JaCoCo}}
    GH -->|docker build| Image[(Docker image)]
    subgraph docker compose
        App[app container<br/>Spring Boot :8080] -->|JDBC| DB[(db container<br/>MySQL 8)]
    end
    Image --> App
    Browser([Browser / Postman]) -->|HTTP + WebSocket| App
```

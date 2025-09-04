# E-commerce Microservices

Projeto de demonstração de arquitetura de microsserviços desenvolvido em Java com Spring Boot, implementando comunicação síncrona (REST) e assíncrona (RabbitMQ) entre serviços.

*O projeto foi desenvolvido como parte do desafio da **DIO (Digital Innovation One)**.*

---

## 🎯 Objetivos do Desafio

Este sistema simula um e-commerce básico com dois microsserviços principais:

- Warehouse Service - Gerenciamento de produtos e estoque
- Storefront Service - Interface de vendas e pedidos
- Frontend - Interface web para demonstração

---

## ⚙️ Funcionalidades

### Warehouse Service
- Criar produtos
- Listar produtos
- Gerenciar estoque
- Publicar eventos de estoque via RabbitMQ

### Storefront Service
- Criar pedidos
- Listar pedidos
- Gerenciar status dos pedidos
- Consumir eventos de estoque via RabbitMQ

### Frontend
- Interface web moderna e responsiva
- Design mobile-first
- Atualizações em tempo real
- Visualização de produtos e pedidos

---

## 🚀 Como Executar
```bash
git clone https://github.com/Keila-Moloni-Stefani/e-commerce.git
cd e-commerce
```

```bash
Executar os Microsserviços
Terminal 1 - Warehouse Service:
cd warehouse
mvn spring-boot:run
```

```bash
Executar os Microsserviços
Terminal 2 - Storefront Service:
cd storefront
mvn spring-boot:run --spring-boot.run.arguments=--server.port=8081
```
---
## 📝 Exemplos de Uso
### Criar Produto
```bash
curl -X POST http://localhost:8080/api/products \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Smartphone Samsung Galaxy",
    "description": "Smartphone Android com 128GB",
    "price": 899.99,
    "stockQuantity": 15,
    "category": "Eletrônicos"
  }'
```
### Criar Pedido
```bash
curl -X POST http://localhost:8081/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "customerEmail": "cliente@exemplo.com",
    "items": [{
      "productId": 1,
      "productName": "Smartphone Samsung Galaxy",
      "unitPrice": 899.99,
      "quantity": 2
    }]
  }'
```
### Atualizar Estoque
```bash
curl -X PUT http://localhost:8080/api/products/1/stock \
  -H "Content-Type: application/json" \
  -d '{
    "quantity": 10
  }'
```
---
## 🔄 Fluxo de Mensageria
sequenceDiagram: participant W as Warehouse / participant R as RabbitMQ / participant S as Storefront
    
    W->>R: Produto criado
    R->>S: Notifica novo produto
    
    W->>R: Estoque atualizado
    R->>S: Notifica mudança estoque
    
    S->>R: Pedido criado
    R->>W: Notifica novo pedido
---

## 🎨 Interface Web
- Design Responsivo - Funciona em desktop e mobile
- UI Moderna - Glassmorphism, gradientes, animações
- Tempo Real - Atualizações automáticas via polling
- Validações - Formulários com validação client-side
- Dashboard - Visualização clara de produtos e pedidos

---
# 👩🏻‍💻Desenvolvedor
Desenvolvido por Keila Moloni Stefani
________________________________________
⭐ Se este projeto foi útil para você, considere dar uma estrela!

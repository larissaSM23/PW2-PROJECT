# Bookstore: Sistema de Compra de Livros com Microsserviços

Projeto final da disciplina de Programação Web 2. E-commerce de livros em que o cliente busca livros, compra e acompanha os seus pedidos. O administrador gerencia o catálogo, o estoque e o andamento dos pedidos.

📄 [Proposta do projeto atualizada](docs/Proposta%20Projeto%20Final%20-%20Larissa%20Martins%20-%20Com%20funcionalidades%20solicitadas.pdf)

O backend foi feito em **Java com Quarkus** e dividido em três microsserviços independentes. Cada serviço tem o seu próprio banco de dados, e eles se comunicam via **MicroProfile REST Client**.

## Arquitetura

```mermaid
flowchart TD
    O[orders-service :8083] -- REST Client --> U[users-service :8082]
    O -- REST Client --> C[catalog-service :8081]
    U --> UDB[(users_db)]
    C --> CDB[(catalog_db)]
    O --> ODB[(orders_db)]
```

| Serviço | Porta | Banco | Responsabilidade |
|---|---|---|---|
| `users-service` | 8082 | `users_db` | Cadastro de usuários, endereços e login (emite o JWT) |
| `catalog-service` | 8081 | `catalog_db` | Catálogo de livros e controle de estoque |
| `orders-service` | 8083 | `orders_db` | Pedidos, pagamento simulado e status. Consulta o users e o catalog |

### Comunicação entre os serviços

- **orders → users:** ao criar um pedido, o orders confirma que o usuário existe. O token do cliente é repassado (`propagateHeaders=Authorization`), então o users-service também verifica se o cliente está pedindo para ele mesmo.
- **orders → catalog:** o orders consulta o preço do livro (`GET /books/{id}`, que é público) e ajusta o estoque (`PATCH /books/{id}/stock`). Para ajustar o estoque, o orders gera **um token próprio com o papel `SERVICE`**. Assim, um cliente não consegue alterar o estoque chamando o catalog diretamente.

## Tecnologias

- Java 25 e Quarkus 3
- Quarkus REST + Jackson
- Hibernate ORM com Panache, MySQL (Dev Services)
- MicroProfile REST Client
- SmallRye JWT (assinatura RS256 e autorização por papéis)
- SmallRye Fault Tolerance (`@Timeout`, `@Retry`, `@Fallback`)
- SmallRye Health
- Micrometer + Prometheus

## Como rodar

### Pré-requisitos

- JDK 25
- **Docker** em execução. O Quarkus Dev Services sobe um container MySQL para cada serviço automaticamente.
- Quarkus CLI (opcional, também dá para usar `./mvnw`)

### Subindo os serviços

Abra **três terminais**, um para cada serviço:

```bash
cd users-service
quarkus dev        # ou: ./mvnw quarkus:dev
```

```bash
cd catalog-service
quarkus dev
```

```bash
cd orders-service
quarkus dev
```

> Os bancos usam `drop-and-create`: a cada vez que um serviço sobe, o banco dele começa vazio.

### Usuário administrador

Ao subir, o `users-service` cria automaticamente um administrador:

| E-mail | Senha |
|---|---|
| `admin@bookstore.com` | `admin123` |

Os usuários criados pelo `POST /users` recebem o papel `CUSTOMER`.

## Autenticação

1. Faça login em `POST http://localhost:8082/login` para receber o token.
2. Envie o token nas requisições protegidas pelo header:

```
Authorization: Bearer <token>
```

O token vale por 2 horas e leva o id do usuário (`sub`) e o papel (`groups`).

| Papel | Quem tem |
|---|---|
| `CUSTOMER` | Clientes cadastrados. Só acessam os próprios dados e pedidos |
| `ADMIN` | Administrador. Acessa tudo e gerencia catálogo e status dos pedidos |
| `SERVICE` | Token interno do orders-service, usado apenas para ajustar estoque |

## Endpoints

### users-service (porta 8082)

| Método | Rota | Acesso | Descrição |
|---|---|---|---|
| POST | `/users` | público | Cadastrar usuário |
| POST | `/login` | público | Autenticar e gerar JWT |
| GET | `/users/{id}` | dono ou ADMIN | Buscar usuário |
| PUT | `/users/{id}` | dono ou ADMIN | Atualizar perfil |
| POST | `/users/{id}/addresses` | dono ou ADMIN | Adicionar endereço |
| GET | `/users/{id}/addresses` | dono ou ADMIN | Listar endereços |

### catalog-service (porta 8081)

| Método | Rota | Acesso | Descrição |
|---|---|---|---|
| POST | `/books` | ADMIN | Cadastrar livro |
| GET | `/books?title=&author=&category=` | público | Listar livros com filtros |
| GET | `/books/{id}` | público | Detalhes do livro |
| GET | `/books/low-stock?threshold=5` | ADMIN | Livros com estoque baixo |
| PUT | `/books/{id}` | ADMIN | Atualizar livro |
| DELETE | `/books/{id}` | ADMIN | Remover livro |
| PATCH | `/books/{id}/stock` | SERVICE ou ADMIN | Ajustar estoque (`{"delta": -2}`) |

### orders-service (porta 8083)

| Método | Rota | Acesso | Descrição |
|---|---|---|---|
| POST | `/orders` | dono ou ADMIN | Criar pedido |
| GET | `/orders/{id}` | dono ou ADMIN | Detalhes do pedido |
| GET | `/orders/user/{userId}` | dono ou ADMIN | Histórico do usuário |
| POST | `/orders/{id}/pay` | dono ou ADMIN | Pagamento simulado (`PIX`, `CARTAO_CREDITO` ou `BOLETO`) |
| PUT | `/orders/{id}/status` | ADMIN | Atualizar status para `SHIPPED` ou `DELIVERED` |
| POST | `/orders/{id}/cancel` | dono ou ADMIN | Cancelar e devolver o estoque |

## Regras de negócio

- **Fluxo de status do pedido:** `CREATED → PAID → SHIPPED → DELIVERED`. O cancelamento só é permitido em `CREATED` ou `PAID`. Uma mudança fora desse fluxo retorna **409**.
- `PAID` só é alcançado pelo `/pay` e `CANCELLED` só pelo `/cancel`. O `PUT /status` recusa esses dois com **400**.
- **Reserva de estoque:** ao criar o pedido, o estoque de cada livro é baixado no catalog. Se algum item falhar (por exemplo, por estoque insuficiente), o estoque já reservado dos itens anteriores é devolvido.
- **Cancelamento:** devolve ao catálogo o estoque de todos os itens.
- O preço do item é gravado no momento da compra (`unitPrice`), e o total é calculado pelo serviço.
- E-mail único no cadastro, preço maior que zero e estoque nunca negativo.

## Tratamento de erros

Todos os serviços devolvem os erros no mesmo formato JSON:

```json
{ "status": 404, "message": "Livro não encontrado: 99" }
```

| Status | Quando |
|---|---|
| 400 | Dados obrigatórios ausentes ou inválidos |
| 401 | Sem token ou token inválido |
| 403 | Papel sem permissão ou recurso de outro usuário |
| 404 | Recurso não encontrado |
| 409 | E-mail duplicado, estoque insuficiente ou mudança de status inválida |
| 503 | Serviço dependente indisponível (fallback da tolerância a falhas) |

## Requisitos não funcionais

| Requisito | Como foi implementado |
|---|---|
| **JWT e papéis** | O users-service assina tokens RS256 (`privateKey.pem`). O catalog e o orders validam com a `publicKey.pem` e o issuer `bookstore-users`. Os endpoints usam `@RolesAllowed` e verificação de dono do recurso. |
| **Tolerância a falhas** | No orders-service, as chamadas ao users e ao catalog usam `@Timeout(2000)`, `@Retry(maxRetries = 2)` e `@Fallback`, que devolve **503**. O ajuste de estoque **não** usa retry, porque repetir a chamada poderia baixar o estoque duas vezes. |
| **Health checks** | `GET /q/health` nos três serviços, incluindo a verificação do banco de dados. |
| **Logging** | Logs com `io.quarkus.logging.Log` nas operações principais e nas falhas (login inválido, estoque insuficiente, serviço indisponível). |
| **Métricas** | `GET /q/metrics` (Prometheus) nos três serviços. O orders expõe o contador `bookstore_orders_placed_total`. |

## Roteiro de teste rápido

1. **Login admin:** `POST :8082/login` com `{"email":"admin@bookstore.com","password":"admin123"}`.
2. **Cadastrar livro (admin):** `POST :8081/books`
   ```json
   { "title": "Dom Casmurro", "author": "Machado de Assis", "description": "Romance",
     "category": "Romance", "price": 4990, "stock": 10 }
   ```
3. **Criar cliente:** `POST :8082/users` com `{"name":"Ana","email":"ana@teste.com","password":"123456"}`, e depois fazer login com ele.
4. **Criar pedido (token do cliente):** `POST :8083/orders`
   ```json
   { "userId": 2, "items": [ { "bookId": 1, "quantity": 2 } ] }
   ```

   Confira em `GET :8081/books/1` que o estoque baixou para 8.

5. **Pagar:** `POST :8083/orders/1/pay`
   ```json
   { "method": "PIX" }
   ```

6. **Enviar e entregar (admin):** `PUT :8083/orders/1/status`
   ```json
   { "status": "SHIPPED" }
   ```
   Depois repita com:
   ```json
   { "status": "DELIVERED" }
   ```

7. **Cancelamento:** crie outro pedido e chame `POST :8083/orders/2/cancel`.

   O estoque do livro volta ao valor anterior.

8. **Segurança:** com o token do cliente, chame `PATCH :8081/books/1/stock`
   ```json
   { "delta": 100 }
   ```
   A resposta deve ser **403**.

9. **Tolerância a falhas:** pare o catalog-service e tente criar um pedido.

   A resposta deve ser **503**.

## Evolução futura

Um chatbot de recomendação com IA: o usuário descreve o tipo de livro que procura, e o sistema sugere títulos do catálogo.
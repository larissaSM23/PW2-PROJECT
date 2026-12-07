package com.larissa.bookstore;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.faulttolerance.Fallback;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.faulttolerance.Timeout;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.microprofile.rest.client.inject.RestClient;

import io.quarkus.logging.Log;
import io.micrometer.core.instrument.MeterRegistry;
import io.quarkus.panache.common.Sort;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/orders")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class OrderResource {
    @Inject
    @RestClient
    UsersClient usersClient;

    @Inject
    @RestClient
    CatalogClient catalogClient;

    @Inject
    JsonWebToken jwt;

    @Inject
    MeterRegistry registry;

    private boolean isAdmin() {
        return jwt.getGroups().contains("ADMIN");
    }

    private boolean isOwner(Long userId) {
        return jwt.getSubject().equals(String.valueOf(userId));
    }

    @POST
    @Transactional
    @RolesAllowed({"CUSTOMER", "ADMIN"})
    public Response create(OrderRequest request){
        if(request == null || request.userId() == null || request.items() == null || request.items().isEmpty()){
            throw new BadRequestException("O pedido precisa de pelo menos um usuário e um item");
        }

        if (!isAdmin() && !isOwner(request.userId())) {
            throw new ForbiddenException("Você não pode criar pedidos para outro usuário");
        }

        validateUser(request.userId());

        Order order = new Order();
        order.userId = request.userId();
        order.status = OrderStatus.CREATED;
        order.createdAt = LocalDateTime.now();

        List<OrderRequest.Item> reserved = new ArrayList<>();
        try {
            for(OrderRequest.Item item : request.items()) {
                if (item.quantity() <= 0) {
                    throw new BadRequestException("A quantidade precisa ser maior que 0");
                }
                CatalogClient.BookDto book = findBook(item.bookId());
                changeStock(item.bookId(), -item.quantity());
                reserved.add(item);

                OrderItem orderItem = new OrderItem();
                orderItem.bookId = item.bookId();
                orderItem.quantity = item.quantity();
                orderItem.unitPrice = book.price();
                order.items.add(orderItem);
                order.total += book.price() * item.quantity();
            }
            order.persist();
        }catch(RuntimeException e){
            restoreStock(reserved);
            throw e;
        }

        registry.counter("bookstore_orders_placed").increment();
        Log.infof("Pedido %d criado pelo usuário %d", order.id, order.userId);
        return Response.status(Response.Status.CREATED).entity(order).build();
    }

    @GET
    @Path("/{id}")
    @RolesAllowed({"CUSTOMER", "ADMIN"})
    public Order findById(@PathParam("id") Long id){
        Order order = Order.findById(id);

        if(order == null){
            throw new NotFoundException("Pedido não encontrado: " + id);
        }

        if (!isAdmin() && !isOwner(order.userId)) {
            throw new ForbiddenException("Você não tem permissão para ver este pedido");
        }

        return order;
    }

    @GET
    @Path("/user/{userId}")
    @RolesAllowed({"CUSTOMER", "ADMIN"})
    public List<Order> listByUser(@PathParam("userId") Long userId){
        if (!isAdmin() && !isOwner(userId)) {
            throw new ForbiddenException("Você não tem permissão para ver os pedidos de outro usuário");
        }

        return Order.list("userId", Sort.by("createdAt").descending(), userId);
    }

    @PUT
    @Path("/{id}/status")
    @Transactional
    @RolesAllowed("ADMIN")
    public Order updateStatus(@PathParam("id") Long id, StatusUpdate update) {
        Order order = Order.findById(id);
        if (order == null) {
            throw new NotFoundException("Pedido não encontrado: " + id);
        }
        
        if (update == null || update.status() == null) {
            throw new BadRequestException("O status é obrigatório");
        }
    
        if (update.status() == OrderStatus.CANCELLED || update.status() == OrderStatus.PAID) {
            throw new BadRequestException("Use POST /orders/{id}/cancel ou POST /orders/{id}/pay");
        }
    
        if (!order.status.canChangeTo(update.status())) {
            throw new WebApplicationException("Mudança de status inválida: " + order.status + " -> " + update.status(),Response.Status.CONFLICT);
        }
        
        order.status = update.status();
        Log.infof("Status do pedido %d alterado para %s", order.id, order.status);
        return order;
    }

    @POST
    @Path("/{id}/cancel")
    @Transactional
    @RolesAllowed({"CUSTOMER", "ADMIN"})
    public Order cancel(@PathParam("id") Long id) {
        Order order = Order.findById(id);
        if (order == null) {
            throw new NotFoundException("Pedido não encontrado: " + id);
        }
    
        if (!isAdmin() && !isOwner(order.userId)) {
            throw new ForbiddenException("Você não tem permissão para cancelar este pedido");
        }

        if (!order.status.canChangeTo(OrderStatus.CANCELLED)) {
            throw new WebApplicationException("O pedido não pode ser cancelado enquanto status for " + order.status,Response.Status.CONFLICT);
        }
    
        for (OrderItem item : order.items) {
            changeStock(item.bookId, item.quantity);
        }
        
        order.status = OrderStatus.CANCELLED;
        Log.infof("Pedido %d cancelado", order.id);
        return order;
    }

    @POST
    @Path("/{id}/pay")
    @Transactional
    @RolesAllowed({"CUSTOMER", "ADMIN"})
    public Order pay(@PathParam("id") Long id, PaymentRequest request) {
        Order order = Order.findById(id);
        if (order == null) {
            throw new NotFoundException("Pedido não encontrado: " + id);
        }
    
        if (!isAdmin() && !isOwner(order.userId)) {
            throw new ForbiddenException("Você não tem permissão para pagar este pedido");
        }

        if (request == null || request.method() == null || !List.of("PIX", "CARTAO_CREDITO", "BOLETO").contains(request.method())) {
            throw new BadRequestException("O método de pagamento precisa ser PIX, CARTAO_CREDITO ou BOLETO");
        }
    
        if (!order.status.canChangeTo(OrderStatus.PAID)) {
            throw new WebApplicationException("O pedido não pode ser pago quando status é " + order.status, Response.Status.CONFLICT);
        }
        
        order.status = OrderStatus.PAID;
        order.paymentMethod = request.method();
        Log.infof("Pedido %d pago com %s", order.id, order.paymentMethod);
        return order;
    }

    @Retry(maxRetries = 2, delay = 200, abortOn = WebApplicationException.class)
    @Timeout(2000)
    @Fallback(fallbackMethod = "usersUnavailable", skipOn = WebApplicationException.class)
    void validateUser(Long userId) {
        try {
            usersClient.findById(userId);
        } catch (WebApplicationException e) {
            if (e.getResponse().getStatus() == 404) {
                throw new NotFoundException("Usuário não encontrado: " + userId);
            }
            throw e;
        }
    }

    void usersUnavailable(Long userId) {
        Log.errorf("users-service indisponível durante a validação do usuário %d", userId);
        throw new WebApplicationException("users-service está indisponível, tente novamente mais tarde", Response.Status.SERVICE_UNAVAILABLE);
    }

    @Retry(maxRetries = 2, delay = 200, abortOn = WebApplicationException.class)
    @Timeout(2000)
    @Fallback(fallbackMethod = "catalogUnavailable", skipOn = WebApplicationException.class)
    CatalogClient.BookDto findBook(Long bookId) {
        try {
            return catalogClient.findById(bookId);
        } catch (WebApplicationException e) {
            if (e.getResponse().getStatus() == 404) {
                throw new NotFoundException("Livro não encontrado: " + bookId);
            }
            throw e;
        }
    }

    CatalogClient.BookDto catalogUnavailable(Long bookId) {
        Log.errorf("catalog-service indisponível durante a leitura de um livro %d", bookId);
        throw new WebApplicationException("catalog-service está indisponível, tente novamente mais tarde", Response.Status.SERVICE_UNAVAILABLE);
    }

    @Timeout(2000)
    @Fallback(fallbackMethod = "stockUnavailable", skipOn = WebApplicationException.class)
    void changeStock(Long bookId, int delta) {
        try {
            catalogClient.updateStock(bookId, new CatalogClient.StockUpdate(delta));
        } catch (WebApplicationException e) {
            if (e.getResponse().getStatus() == 409) {
                throw new WebApplicationException("Estoque insuficiente para o livro " + bookId, Response.Status.CONFLICT);
            }
            throw e;
        }
    }

    void stockUnavailable(Long bookId, int delta) {
        Log.errorf("catalog-service indisponível durante a atualização do estoque do livro %d", bookId);
        throw new WebApplicationException("catalog-service indisponível, tente novamente mais tarde", Response.Status.SERVICE_UNAVAILABLE);
    }

    private void restoreStock(List<OrderRequest.Item> reserved){
        for(OrderRequest.Item item : reserved){
            try{
                catalogClient.updateStock(item.bookId(), new CatalogClient.StockUpdate(item.quantity()));
            }catch(RuntimeException e){
                Log.errorf("Não foi possível repor o estoque do livro %d: %s", item.bookId(), e.getMessage());
            }
        }
    }
}
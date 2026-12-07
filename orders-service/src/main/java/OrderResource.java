import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.microprofile.rest.client.inject.RestClient;

import io.quarkus.logging.Log;
import io.quarkus.panache.common.Sort;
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

    @POST
    @Transactional
    public Response create(OrderRequest request){
        if(request.userId() == null || request.items() == null || request.items().isEmpty()){
            throw new BadRequestException("O pedido precisa de pelo menos um usuário e um item");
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
                reserveStock(item.bookId(), item.quantity());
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

        Log.infof("Pedido %d criado pelo usuário %d", order.id, order.userId);
        return Response.status(Response.Status.CREATED).entity(order).build();
    }

    @GET
    @Path("/{id}")
    public Order findById(@PathParam("id") Long id){
        Order order = Order.findById(id);

        if(order == null){
            throw new NotFoundException("Pedido não encontrado: " + id);
        }
        return order;
    }

    @GET
    @Path("/user/{userId}")
    public List<Order> listByUser(@PathParam("userId") Long userId){
        return Order.list("userId", Sort.by("createdAt").descending(), userId);
    }

    @PUT
    @Path("/{id}/status")
    @Transactional
    public Order updateStatus(@PathParam("id") Long id, StatusUpdate update) {
        Order order = Order.findById(id);
        if (order == null) {
            throw new NotFoundException("Pedido não encontrado: " + id);
        }
        
        if (update.status() == null) {
            throw new BadRequestException("O status é obrigatório");
        }
    
        if (update.status() == OrderStatus.CANCELLED) {
            throw new BadRequestException("Use POST /orders/{id}/cancel para cancelar um pedido");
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
    public Order cancel(@PathParam("id") Long id) {
        Order order = Order.findById(id);
        if (order == null) {
            throw new NotFoundException("Pedido não encontrado: " + id);
        }
    
        if (!order.status.canChangeTo(OrderStatus.CANCELLED)) {
            throw new WebApplicationException("O pedido não pode ser cancelado enquanto status for " + order.status,Response.Status.CONFLICT);
        }
    
        for (OrderItem item : order.items) {
            catalogClient.updateStock(item.bookId, new CatalogClient.StockUpdate(item.quantity));
        }
        
        order.status = OrderStatus.CANCELLED;
        Log.infof("Pedido %d cancelado", order.id);
        return order;
    }

    private void validateUser(Long userId){
        try{
            usersClient.findById(userId);
        }catch(WebApplicationException e){
            if(e.getResponse().getStatus() == 404){
                throw new NotFoundException("Usuário não encontrado: " + userId);
            }
            throw e;
        }
    }

    private CatalogClient.BookDto findBook(Long bookId) {
        try {
            return catalogClient.findById(bookId);
        } catch (WebApplicationException e) {
            if (e.getResponse().getStatus() == 404) {
                throw new NotFoundException("Livro não encontrado: " + bookId);
            }
            throw e;
        }
    }

    private void reserveStock(Long bookId, int quantity){
        try{
            catalogClient.updateStock(bookId, new CatalogClient.StockUpdate(-quantity));
        }catch (WebApplicationException e){
            if(e.getResponse().getStatus() == 409){
                throw new WebApplicationException("Estoque insuficiente deste livro: " + bookId, Response.Status.CONFLICT);
            }
            throw e;
        }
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
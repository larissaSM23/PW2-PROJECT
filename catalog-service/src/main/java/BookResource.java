import java.util.List;

import jakarta.annotation.security.RolesAllowed;
import io.quarkus.logging.Log;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/books")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class BookResource {
    @POST
    @Transactional
    @RolesAllowed("ADMIN")
    public Response create(Book book) {
        validate(book);
        book.persist();
        Log.infof("Livro criado: id=%d, título=%s", book.id, book.getTitle());
        return Response.status(Response.Status.CREATED).entity(book).build();
    }

    @GET
    public List<Book> list(@QueryParam("title") String title, @QueryParam("author") String author,
            @QueryParam("category") String category) {
        if (category != null) {
            return Book.list("category", category);
        }

        if (title != null) {
            return Book.list("lower(title) like ?1", "%" + title.toLowerCase() + "%");
        }

        if (author != null) {
            return Book.list("lower(author) like ?1", "%" + author.toLowerCase() + "%");
        }

        return Book.listAll();
    }

    @GET
    @Path("/{id}")
    public Book findById(@PathParam("id") Long id) {
        Book book = Book.findById(id);
        if (book == null) {
            throw new NotFoundException("Livro não encontrado: " + id);
        }
        return book;
    }

    @GET
    @Path("/low-stock")
    @RolesAllowed("ADMIN")
    public List<Book> lowStock(@QueryParam("threshold") @DefaultValue("5") int threshold) {
        if (threshold < 0) {
            throw new BadRequestException("O limite não deve ser negativo");
        }
        return Book.list("stock <= ?1 order by stock asc", threshold);
    }

    @PUT
    @Path("/{id}")
    @Transactional
    @RolesAllowed("ADMIN")
    public Book update(@PathParam("id") Long id, Book newData) {
        Book book = Book.findById(id);
        if (book == null) {
            throw new NotFoundException("Livro não encontrado: " + id);
        }

        validate(newData);

        book.setTitle(newData.getTitle());
        book.setAuthor(newData.getAuthor());
        book.setDescription(newData.getDescription());
        book.setCategory(newData.getCategory());
        book.setPrice(newData.getPrice());
        book.setStock(newData.getStock());

        Log.infof("Livro %d atualizado", book.id);
        return book;
    }

    @DELETE
    @Path("/{id}")
    @Transactional
    @RolesAllowed("ADMIN")
    public void delete(@PathParam("id") Long id) {
        boolean deleted = Book.deleteById(id);
        if (!deleted) {
            throw new NotFoundException("Livro não encontrado: " + id);
        }

        Log.infof("Livro %d apagado", id);
    }

    @PATCH
    @Path("/{id}/stock")
    @Transactional
    @RolesAllowed({ "SERVICE", "ADMIN" })
    public Book updateStock(@PathParam("id") Long id, StockUpdate update) {
        Book book = Book.findById(id);
        if (book == null) {
            throw new NotFoundException("Livro não encontrado: " + id);
        }

        if (update == null) {
            throw new BadRequestException("O campo delta é obrigatório");
        }

        int newStock = book.getStock() + update.delta();
        if (newStock < 0) {
            Log.warnf("Estoque insuficiente para o livro %d: solicitado %d, disponível %d", id, -update.delta(),
                    book.getStock());
            throw new WebApplicationException("Estoque insuficiente", Response.Status.CONFLICT);
        }

        book.setStock(newStock);
        Log.infof("O estoque do livro %d mudou em %d, novo estoque %d", id, update.delta(), newStock);
        return book;
    }

    private void validate(Book book) {
        if (book == null) {
            throw new BadRequestException("Os dados do livro são obrigatórios");
        }

        if (book.getTitle() == null || book.getTitle().isBlank()) {
            throw new BadRequestException("O título é obrigatório");
        }

        if (book.getAuthor() == null || book.getAuthor().isBlank()) {
            throw new BadRequestException("O autor é obrigatório");
        }

        if (book.getCategory() == null || book.getCategory().isBlank()) {
            throw new BadRequestException("A categoria é obrigatória");
        }

        if (book.getPrice() <= 0) {
            throw new BadRequestException("O preço precisa ser maior que 0");
        }

        if (book.getStock() < 0) {
            throw new BadRequestException("O estoque não pode ser negativo");
        }
    }
}
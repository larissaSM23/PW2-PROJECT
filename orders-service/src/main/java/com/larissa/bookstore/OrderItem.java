package com.larissa.bookstore;
import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Entity;

@Entity
public class OrderItem extends PanacheEntity{
    public Long bookId;
    public int quantity;
    public Long unitPrice;
}
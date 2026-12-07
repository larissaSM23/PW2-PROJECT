package com.larissa.bookstore;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "orders")
public class Order extends PanacheEntity{
    public Long userId;
    public String paymentMethod;

    @Enumerated(EnumType.STRING)
    public OrderStatus status;

    public Long total = 0L;
    public LocalDateTime createdAt;

    @OneToMany(cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    @JoinColumn(name = "order_id")
    public List<OrderItem> items = new ArrayList<>();
}
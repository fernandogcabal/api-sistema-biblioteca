package com.biblioteca.api_sistema_biblioteca.model;

import com.biblioteca.api_sistema_biblioteca.model.enums.BookFormat;
import com.biblioteca.api_sistema_biblioteca.model.enums.ReadingStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate; // 💡 Importante para la auditoría
import org.springframework.data.annotation.LastModifiedDate; // 💡 Importante para la auditoría
import org.springframework.data.jpa.domain.support.AuditingEntityListener; // 💡 Importante para el listener
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@EntityListeners(AuditingEntityListener.class) // 💡 Activa el "oyente" de eventos de auditoría para esta tabla
@Table(name = "books",
uniqueConstraints = @UniqueConstraint(name = "uk_books_user_isbn", columnNames = {"user_id", "isbn"}
))
public class Book {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;
    private String author;

    @Column(length = 20)
    private String isbn;

    @Enumerated(EnumType.STRING)
    @Column(name = "reading_status", nullable = false)
    private ReadingStatus readingStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BookFormat format;

    private boolean available;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    // Bloqueo optimista: Hibernate guarda con "UPDATE ... WHERE version = ?" y lo incrementa.
    // Si otra petición guardó el libro entre nuestra lectura y nuestro guardado, no se actualiza
    // ninguna fila y se lanza ObjectOptimisticLockingFailureException (-> 409), en vez de
    // sobrescribir en silencio sus cambios (p. ej. un "available" que no enviamos).
    // La columna (con "default 0") se crea en la migración V1 de Flyway.
    @Version
    @Column(nullable = false, columnDefinition = "bigint default 0")
    private long version;

    // 💡 CAMPO 1: Fecha de Creación automática
    @CreatedDate
    @Column(name = "created_at", updatable = false, nullable = false)
    private LocalDateTime createdAt;

    // 💡 CAMPO 2: Fecha de Última Modificación automática
    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
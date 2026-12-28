package com.biblioteca.api_sistema_biblioteca.repository;

import com.biblioteca.api_sistema_biblioteca.model.Book;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface BookRepository extends JpaRepository<Book, Long> {
    // Todas las consultas filtran por el dueño (book.user.username), para que nadie vea libros ajenos.
    Page<Book> findByUserUsername(String username, Pageable pageable);

    // 💡 Libros del usuario cuyo título contenga la palabra ingresada (ignora mayúsculas/minúsculas)
    Page<Book> findByUserUsernameAndTitleContainingIgnoreCase(String username, String title, Pageable pageable);

    Optional<Book> findByIdAndUserUsername(Long id, String username);
}

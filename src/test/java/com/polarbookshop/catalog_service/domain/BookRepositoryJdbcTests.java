package com.polarbookshop.catalog_service.domain;

import java.util.Optional;
import java.util.stream.StreamSupport;

import com.polarbookshop.catalog_service.config.DataConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.data.jdbc.DataJdbcTest;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

import org.springframework.dao.OptimisticLockingFailureException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJdbcTest
@Import(DataConfig.class)            // auditing is not part of the slice by default
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
                                     // do not swap in an embedded database
@ActiveProfiles("integration")       // use the Testcontainers URL
class BookRepositoryJdbcTests {

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private JdbcAggregateTemplate jdbcAggregateTemplate;  // lower-level setup tool

    @Test
    void findBookByIsbnWhenExisting() {
        var isbn = "1234561237";
        var book = Book.of(isbn, "Title", "Author", 12.90);
        jdbcAggregateTemplate.insert(book);   // arrange without the repository under test

        Optional<Book> actual = bookRepository.findByIsbn(isbn);

        assertThat(actual).isPresent();
        assertThat(actual.get().isbn()).isEqualTo(isbn);
    }

    @Test
    void findBookByIsbnWhenNotExisting() {
        assertThat(bookRepository.findByIsbn("1234561238")).isEmpty();
    }

    @Test
    void findAllBooks() {
        var book1 = Book.of("1234561235", "Title", "Author", 12.90);
        var book2 = Book.of("1234561236", "Title", "Author", 12.90);
        jdbcAggregateTemplate.insert(book1);
        jdbcAggregateTemplate.insert(book2);

        Iterable<Book> actual = bookRepository.findAll();

        assertThat(StreamSupport.stream(actual.spliterator(), false)
            .filter(b -> b.isbn().equals(book1.isbn()) || b.isbn().equals(book2.isbn()))
            .toList()).hasSize(2);
    }

    @Test
    void existsByIsbnWhenExisting() {
        var isbn = "1234561239";
        jdbcAggregateTemplate.insert(Book.of(isbn, "Title", "Author", 12.90));

        assertThat(bookRepository.existsByIsbn(isbn)).isTrue();
    }

    @Test
    void existsByIsbnWhenNotExisting() {
        assertThat(bookRepository.existsByIsbn("1234561240")).isFalse();
    }

    @Test
    void deleteByIsbn() {
        var isbn = "1234561241";
        var persisted = jdbcAggregateTemplate.insert(Book.of(isbn, "Title", "Author", 12.90));

        bookRepository.deleteByIsbn(isbn);

        assertThat(jdbcAggregateTemplate.findById(persisted.id(), Book.class)).isNull();
    }

    @Test
    void createdDateIsSetOnSave() {
        var saved = bookRepository.save(Book.of("1234561242", "Title", "Author", 12.90));

        assertThat(saved.id()).isNotNull();
        assertThat(saved.createdDate()).isNotNull();
        assertThat(saved.lastModifiedDate()).isNotNull();
    }

    @Test
    void publisherIsPersisted() {
        bookRepository.save(Book.of("1234562004", "Title", "Author", 12.90, "Polarsophia"));

        var found = bookRepository.findByIsbn("1234562004");

        assertThat(found).isPresent();
        assertThat(found.get().publisher()).isEqualTo("Polarsophia");
    }

    @Test
    void publisherIsOptional() {
        bookRepository.save(Book.of("1234562005", "Title", "Author", 12.90));

        var found = bookRepository.findByIsbn("1234562005");

        assertThat(found).isPresent();
        assertThat(found.get().publisher()).isNull();
    }

    //ex2
    @Test
    void findByAuthorReturnsOnlyThatAuthorsBooks() {
        jdbcAggregateTemplate.insert(Book.of("1236542001", "Title A", "A Author A", 15.02));
        jdbcAggregateTemplate.insert(Book.of("1236542002", "Title B", "A Author A", 16.03));
        jdbcAggregateTemplate.insert(Book.of("1236542003", "Title C", "B Author B", 17.04));

        Iterable<Book> actual = bookRepository.findByAuthor("A Author A");

        assertThat(actual).hasSize(2);
        assertThat(actual).allMatch(book -> book.author().equals("A Author A"));
    }
    
    @Test
    void staleUpdateThrowsOptimisticLockingFailure() {
        jdbcAggregateTemplate.insert(Book.of("1236543001", "Title", "Author", 12.90));
        var first = bookRepository.findByIsbn("1236543001").get();
        var second = bookRepository.findByIsbn("1236543001").get();  

        bookRepository.save(new Book(first.id(), first.isbn(), "C1", first.author(),
            first.price(), first.publisher(), first.createdDate(), first.lastModifiedDate(), first.createdBy(), first.lastModifiedBy(),
            first.version()));

        var stale = new Book(second.id(), second.isbn(), "C2", second.author(),
            second.price(), second.publisher(), second.createdDate(), second.lastModifiedDate(), second.createdBy(), second.lastModifiedBy(),
            second.version());
        assertThatThrownBy(() -> bookRepository.save(stale)).isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void whenCreateBookNotAuthenticatedThenNoAuditMetadata() {
        var created = bookRepository.save(Book.of("1232343456", "Title", "Author", 12.90));
        assertThat(created.createdBy()).isNull();
        assertThat(created.lastModifiedBy()).isNull();
    }

    @Test
    @WithMockUser("john")                      // runs in an authenticated context
    void whenCreateBookAuthenticatedThenAuditMetadata() {
        var created = bookRepository.save(Book.of("1232343457", "Title", "Author", 12.90));
        assertThat(created.createdBy()).isEqualTo("john");
        assertThat(created.lastModifiedBy()).isEqualTo("john");
    }
}

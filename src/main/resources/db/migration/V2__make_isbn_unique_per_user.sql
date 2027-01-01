-- ISBN is now unique per user, so different users can own the same book.
ALTER TABLE books DROP CONSTRAINT ukkibbepcitr0a3cpk3rfr7nihn;

ALTER TABLE books ADD CONSTRAINT uk_books_user_isbn UNIQUE (user_id, isbn);
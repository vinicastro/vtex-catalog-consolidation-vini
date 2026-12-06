CREATE TABLE Product (
    Id INTEGER PRIMARY KEY AUTOINCREMENT,
    Name TEXT NOT NULL,
    Brand TEXT,
    Category TEXT
);
CREATE TABLE SellerProduct (
    Id INTEGER PRIMARY KEY AUTOINCREMENT,
    SellerName TEXT NOT NULL,
    ProductId INTEGER CONSTRAINT FK_Product_Id REFERENCES Product (Id) NOT NULL,
    SellerProductId INTEGER NOT NULL
);

INSERT INTO Product VALUES (2, 'Produto Alfa', NULL, 'Categoria A'),
                           (7, 'Produto Beta', 'Marca B', NULL),
                           (40, 'Produto removido', NULL, NULL);
DELETE FROM Product WHERE Id = 40;
INSERT INTO SellerProduct VALUES (3, '  Loja Á  B ', 2, 901),
                                 (8, 'LOJA Á  B', 7, 901),
                                 (50, 'Vínculo removido', 7, 902);
DELETE FROM SellerProduct WHERE Id = 50;

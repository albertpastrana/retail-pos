# Retail POS 3.4.0

**Obre la llista de clients directament des de la pantalla de venda.**

Retail POS 3.4.0 permet als rols de venedor i empleat accedir a la llista de clients existent des de la navegació principal. Els encarregats i administradors mantenen l’accés actual. La fitxa del client i els fluxos del compte i de liquidació de visites no canvien.

## Cerca clients mentre atens una venda

Els caixers amb el rol de venedor o empleat poden obrir **Clients** des de la navegació lateral i utilitzar la llista de clients i la fitxa existents. Això permet consultar clients sense sortir del flux habitual de venda per anar a l’administració. Els permisos del rol continuen determinant l’accés.

## Actualització des de la 3.3.0

Aquesta versió afegeix la migració **V65**. A les bases de dades existents, concedeix el permís de llista de clients al rol d’empleat instal·lat i conserva la resta dels seus permisos personalitzats. Les plantilles predeterminades dels rols de venedor i empleat també inclouen aquest permís. La migració s’aplica automàticament en iniciar l’aplicació; fes una còpia de seguretat de la base de dades de la botiga abans d’actualitzar.

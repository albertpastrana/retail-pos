# Retail POS 3.8.0

**Gestiona quantitats de comandes, liquida un tiquet concret del compte i combina pagaments amb targeta.**

Retail POS 3.8.0 millora la reposició, la recepció de mercaderia, els comptes de clients i la gestió de tiquets, amb icones i diàlegs compartits més clars.

## Quantitats i comandes de clients durant la recepció

Les reposicions de botiga i les comandes de clients tenen quantitats enteres positives; les sol·licituds existents passen a tenir una unitat. Les quantitats apareixen a les llistes, els detalls, la recepció i els tiquets de recollida. Les exportacions a proveïdors sumen les sol·licituds del mateix producte exacte del catàleg; els productes manuals i les exportacions amb detalls interns continuen separats.

En escanejar o seleccionar productes rebuts, els indicadors de comanda i els detalls de client, nota i quantitat ajuden a separar la mercaderia abans de la revisió final. Escanejar no reserva estoc, no canvia estats, no envia missatges ni marca clients com a avisats.

La recepció cobreix quantitats completes: primer les comandes de clients (demanades, després pendents, les més antigues primer dins de cada estat) i després les reposicions demanades de botiga amb les unitats restants. Les sol·licituds que no hi caben continuen obertes; no s’acumulen quantitats parcials d’una sol·licitud entre recepcions. L’estoc només varia segons les unitats realment rebudes.

A Administració també pots canviar l’estat de diverses reposicions amb una única acció confirmada. S’actualitza tot el lot o no se’n modifica cap; per lliurar-les, totes han d’estar rebudes i tenir client. Aquesta acció d’estat no mou estoc ni envia avisos.

## Cobra o retorna un tiquet concret del compte

Tria una venda pendent abans de cobrar o retornar des del compte d’un client. Si només en queda una, s’obre directament. Els cobraments totals, parcials o combinats i les devolucions només afecten aquella venda; si la devolució supera el seu pendent, es retorna l’excés en lloc de reduir una altra venda.

Les assignacions es desen per tiquet. La migració conserva el repartiment anterior de devolucions vinculades i antiguitat, sense reescriure tiquets ni el deute global. Els rebuts de cobrament identifiquen la venda triada; no es poden editar ni eliminar vendes amb assignacions dependents fins a revertir aquells moviments.

## Combina pagaments amb targeta i cerca tiquets a la mateixa pantalla

- Introdueix un import menor amb targeta i completa la venda amb efectiu o una altra targeta. El terminal extern continua sent manual: registra només pagaments ja completats allà. Les devolucions íntegres amb targeta mantenen el comportament anterior.
- Cerca a tot l’historial des d’un únic camp per número de tiquet, client, venedor, nom de producte, referència o codi de barres. Els filtres opcionals de dates, import i venda/devolució són al costat de la previsualització. La cerca de text mostra Vendes per defecte; tria Devolucions/Tots per incloure devolucions, o escaneja el codi d’un tiquet de devolució.
- Les accions del tiquet queden desactivades mentre la cerca està pendent o ha fallat, per evitar operar sobre una selecció antiga. La navegació d’edició de vendes passa a dir-se Gestió de tiquets.

## Correccions i millores d’interfície

- Afegir, editar o eliminar línies d’una venda de recollida actualitza immediatament impostos i totals.
- Duplicar un producte deixa buit el codi de barres principal, sense modificar el producte original.
- Les icones SVG compartides s’adapten al tema i el fons enfosquit dels diàlegs modals ajuda a distingir l’acció activa. Els botons de dies del calendari conserven la mida natural del text.
- La plantilla font del rebut de tancament inclou l’efectiu esperat. Aquesta versió no actualitza automàticament les plantilles d’impressió ja desades a la base de dades.

## Actualització des de la 3.7.0

**Fes una còpia de seguretat de la base de dades, atura totes les caixes i actualitza-les conjuntament abans de reprendre les operacions de comptes. No barregis versions antigues i noves que escriguin al compte.**

S’apliquen automàticament **V68** (quantitats, les files existents passen a una unitat), **V69** (assignacions per tiquet del compte i repartiment històric) i **V70** (retirada dels recursos antics `Button.Print` i `Button.OpenDrawer` per al sistema compartit d’icones).

V69 no reescriu tiquets, estoc ni el deute global del client. Una aplicació antiga no pot mostrar correctament les noves assignacions per tiquet: tornar només a un executable anterior no desfà els canvis comptables. Conserva la còpia i un pla de restauració provat.

# Retail POS 3.2.0

**Troba els productes més de pressa. Consulta xifres més clares. Descobreix les novetats sense sortir del TPV.**

Retail POS 3.2.0 incorpora millores pràctiques per atendre la clientela i revisar el negoci: una cerca de productes més flexible, preus més coherents entre pantalles, vendes agrupades per model i notes de versió disponibles dins l’aplicació en anglès, català i castellà.

## Troba el producte amb la informació que tens

Una mateixa cerca ja pot combinar paraules de diferents camps de la fitxa del producte. Escriu una part del nom juntament amb la marca, la referència, el model, el codi de barres o la categoria: cada paraula ha de coincidir en algun camp, sense haver de saber en quin es troba.

El cercador de vendes, l’administració de productes i la vista general d’estoc comparteixen aquest criteri de cerca. El filtre de categoria continua disponible per acotar els resultats sense perdre la flexibilitat del camp de text.

## Tingues el preu de venda a la vista

Els botons del catàleg ara mostren un preu al costat del nom del producte, i el cercador compartit mostra el PVP amb impostos des de qualsevol pantalla, també a reposició.

Quan s’obre des d’una venda, el cercador conserva la data del tiquet i el context fiscal del client. Els preus dels botons del catàleg continuen respectant la configuració existent de visualització dels impostos.

## Revisa les vendes per model i amb impostos

La visió del negoci agrupa les talles i els colors d’un mateix model desat a la llista de més venuts i els ordena per les unitats totals venudes. Així és més fàcil identificar quins models tenen sortida, sense haver d’interpretar cada variant per separat.

Els imports de vendes per producte inclouen els impostos, i els totals de la visió del negoci segueixen els imports dels pagaments registrats, incloses les vendes carregades al compte del client. El repartiment dels impostos als informes de productes també tracta de manera més coherent els impostos compostos i els canvis amb base imposable neta zero; no modifica els tiquets desats.

## Tria les dates de la mateixa manera als informes

Vendes per producte, vendes per forma de pagament, resum d’impostos, informes de tancament de caixa i cerca de tiquets ja comparteixen un únic calendari d’intervals. Tria el primer i l’últim dia al mateix diàleg i comprova l’interval ressaltat abans d’aplicar-lo.

La cerca de tiquets inclou l’últim dia sencer i permet esborrar les dates per cercar sense aquesta restricció. Cancel·lar conserva la selecció anterior, i cada informe manté la seva manera habitual de carregar les dades.

## Edita el catàleg amb més confiança

Canviar una marca conserva la identitat del model desat del producte, de manera que les variants es mantenen agrupades en lloc de reinterpretar-se a partir del nom de la nova marca. Les importacions de catàleg i les eines de preus també respecten els models indicats explícitament.

Tornar a entrar a Productes després de desar ja no mostra un avís fals de canvis pendents. Les modificacions reals continuen oferint Cancel·la, Descarta i Desa, amb la confirmació traduïda a l’anglès, el català i el castellà.

## Llegeix les novetats dins l’aplicació

Després d’actualitzar, la primera persona que entra a l’espai de treball de cada terminal veu un resum breu una sola vegada, en l’idioma de l’aplicació. També funciona després d’una instal·lació manual o amb la comprovació d’actualitzacions desactivada.

Menú > Novetats manté tot l’historial de versions inclòs disponible sense connexió i per a tots els rols. Les notes de la 3.2.0 s’inclouen en anglès, català i castellà; les versions anteriors mostren la traducció disponible o, si no n’hi ha, el text anglès. Les accions accessibles amb teclat i el desplaçament del contingut permeten llegir tant el resum com les notes completes en finestres més petites.

## Revisa les integracions especials de codis de barres

Els formats de codi de barres amb import incorporat ara estan desactivats si no s’habiliten expressament a cada terminal. Els codis complets de producte i els seus àlies tenen prioritat; si el codi complet es troba al catàleg de suport, se segueix el procés habitual d’alta abans de considerar cap format opcional d’import.

Les instal·lacions que utilitzen els formats antics de tiquet extern o preu variable han de revisar la configuració local d’arrencada. Cal definir `scanner.embedded.ticketPrefix` i/o `scanner.embedded.pricePrefix` amb els prefixos diferents de tres dígits que corresponguin; les convencions anteriors eren `250` i `210`, respectivament. Aquests formats requereixen un EAN-13 vàlid amb el dígit de control correcte. És una configuració local de cada terminal, no una nova opció a la pantalla de configuració.

## Actualització des de la 3.1.0

Fes una còpia de seguretat de la base de dades de la botiga abans d’instal·lar l’actualització. El pas de la 3.1.0 a la 3.2.0 no afegeix cap migració de base de dades; les instal·lacions de versions anteriors sí que apliquen les actualitzacions intermèdies.

Si cal tornar a la versió anterior, conserva conjuntament l’aplicació anterior i la còpia de la base de dades feta abans d’actualitzar. Restaurar aquesta còpia elimina de la base restaurada les vendes i altres operacions registrades després de fer-la. Atura tots els terminals i qualsevol altre procés que escrigui a la base de dades abans de copiar la base actual, i mantén-los aturats fins que s’hagi completat la restauració. Fes servir la còpia conservada de la base actual per conciliar les operacions posteriors a l’actualització que calgui conservar.

Hi ha paquets portables per a Windows, Linux, Mac Intel i Mac amb Apple Silicon, amb Java 21 inclòs.

# Estoc i catàleg

**Situació:** Cal cercar productes, crear-ne un des d'un catàleg, demanar una reposició o registrar l'entrada de mercaderia.

## Cercar i crear un producte

1. Des de vendes, cerca pel nom, la referència/model, la categoria, la marca o la família.
2. Si un EAN és al catàleg compartit, el caixer pot obrir el diàleg de creació amb les dades del producte. Consulta [el flux de fallback](producte-no-trobat.md) per a les variants i l'estoc inicial.
3. Revisa el nom, la referència, la talla, el color, el preu i la categoria.
4. Desa només quan les dades siguin correctes.

Un producte venible és una fila per EAN. Les talles i els colors són variants del model, no atributs que facin triar una mida després d'escanejar.

## EAN desconegut

Si l'EAN no existeix ni a `PRODUCTS` ni al catàleg de fallback, vendes mostra un avís sota el teclat i no obre un diàleg de creació. Guarda el codi i passa'l a la persona d'estoc.

La cua compartida `PENDING_BARCODES` encara no està disponible. No assumeixis que un altre caixer pot veure aquest avís.

## Reposició i encàrrecs

1. Obre **Reposició i encàrrecs** i prem **Nova sol·licitud**.
2. Escaneja o introdueix l'EAN. Si no trobes el producte, cerca'l o introdueix una descripció manual.
3. Si és una petició d'una clienta, associa-hi la clienta i afegeix una nota si cal.
4. Indica les **Unitats** i desa la sol·licitud, tant si és una reposició com un encàrrec. El valor inicial és 1; pots escriure la quantitat o utilitzar `−` i `+`, i corregir-la després al detall.
5. Des de la llista, passa l'estat de **Pendent** a **Encarregat** quan s'hagi demanat al proveïdor i a **Rebut** quan arribi. Pots reobrir una entrada si l'encàrrec es cancel·la o no arriba.

Crear un encàrrec no crea una venda ni reserva estoc. Les reposicions obertes del mateix producte es reutilitzen per evitar duplicats; els encàrrecs de clienta són entrades separades.

La llista mostra les unitats de cada petició. En compartir la comanda amb el majorista, se sumen les del mateix producte i variant del catàleg, sense ajuntar els encàrrecs dins del programa. Les entrades manuals es mantenen separades. Si inclous opcionalment noms de clientes o notes, cada petició conserva la seva línia i quantitat.

### Passar un encàrrec al tiquet

1. A **Clientes**, selecciona la clienta. Al **Resum** o a **Encàrrecs**, prem **Passar al tiquet** quan hi hagi productes **Per recollir**.
2. S'obre Vendes amb tots els encàrrecs rebuts d'aquesta clienta: les unitats demanades de cada entrada, amb el preu actual del catàleg. El recordatori dels productes que cal afegir manualment també n'indica la quantitat quan és superior a 1.
3. Si el tiquet actual no tenia clienta, s'hi afegeixen els productes i s'hi assigna aquesta clienta. Si ja en tenia una, encara que sigui la mateixa, es conserva aparcat i se'n crea un de nou.
4. Continua la venda i cobra amb normalitat.

Els encàrrecs es marquen com a **Entregat** en passar-los al tiquet. Treure un producte o cancel·lar la venda **no els reobre**. Els encàrrecs pendents o encara encarregats no es passen al tiquet.

Si un producte manual no es pot identificar pel seu EAN o ja no existeix al catàleg, els altres productes es passen igualment. Un avís mostra els que has d'afegir manualment al tiquet; no se n'inventa el preu. Tots els encàrrecs rebuts queden **Entregat**, també els que has d'afegir manualment. Si tots són manuals, s'obre el tiquet amb la clienta perquè els hi afegeixis. Si falla el desament del traspàs, no es lliura cap encàrrec.

El recordatori dels productes manuals queda desat amb el tiquet i es torna a mostrar quan es recupera o es passa a una altra caixa. Comprova que tots hi són abans de cobrar; el programa no comprova automàticament que els hagis afegit.

Una altra recollida sobre el mateix tiquet també torna a mostrar els recordatoris anteriors. Aquesta informació temporal no es desa com a atributs del rebut definitiu.

Les persones amb accés a Vendes compartides poden llegir aquesta informació mínima per completar la venda: descripció/codi dels productes i el nom de la clienta original quan és diferent de la del tiquet. No s'hi inclouen notes de l'encàrrec, dades de contacte/proveïdor ni l'historial d'encàrrecs. Iniciar la recollida i marcar els encàrrecs com a lliurats continua requerint accés a Reposició.

Aquesta acció requereix el mode de tiquets **Standard**, amb desament i recuperació de tiquets compartits, i accés tant a Vendes com a Reposició; no està disponible en mode **Simple**. Actualitza totes les caixes que comparteixen tiquets abans d'utilitzar-la. Abans de tornar a una versió anterior, resol o cancel·la explícitament tots els tiquets buits d'encàrrecs i qualsevol tiquet amb productes i recordatoris d'entrada manual, amb la versió nova. Les versions anteriors no mostren aquests recordatoris. Si canvies o treus la clienta d'un tiquet d'encàrrecs, els recordatoris d'una altra clienta en mostren el nom original, també si afegeixes una altra recollida a la venda sense clienta.

## Entrada de mercaderia

L'entrada de mercaderia es registra des de **Estoc → Diari d'estoc**. Marcar una reposició com a **Rebuda** no actualitza l'estoc. Una comanda és una intenció de compra; una entrada al diari és el moviment que omple l'estoc.

En revisar una entrada de mercaderia, l'avís d'encàrrecs mostra les unitats de cada clienta per saber què cal apartar. Només es dona automàticament per rebuda una petició si hi caben totes les unitats demanades: primer els encàrrecs de clientes i després les reposicions de botiga amb les unitats restants. No es porta el compte de recepcions parcials entre entrades ni es reserva estoc automàticament.

## Imports i preus

Els fitxers TSV es preparen fora de l'aplicació. L'importador és una eina d'inicialització, no un backup. Les regles de preu poden proposar el preu de venda, però revisa sempre els casos excepcionals abans de desar.

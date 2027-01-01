# Vendre a compte, acceptar devolucions i cobrar el saldo

**Situació:** Una clienta s'endú articles a compte, en retorna alguns o paga tot o part del que deu.

La clienta té un únic saldo, amb un import pendent per a cada venda. Una venda a compte l'augmenta; una devolució al compte o un cobrament el redueix. **Cobrar o retornar** només afecta el tiquet que tries i deixa els altres intactes. Aquest saldo és independent dels vals regal i del carnet de fidelització en paper.

## Vendre articles a compte

1. [Selecciona la clienta](client-al-tiquet.md), afegeix els articles i comprova el total.
2. Prem **Igual** i escull **A compte**.
3. Revisa la clienta, el deute actual i el límit. Si el límit impedeix la venda, demana que una supervisora el revisi.
4. Confirma el pagament per desar la venda a compte.

**Exemple:** Quatre articles de 50 € formen una venda de 200 €. La clienta deu 200 € i encara no s'ha cobrat cap efectiu.

![Venda de 200 € a compte amb dades fictícies](../../assets/credit-account/sale-on-account.png)

## Obrir el compte

Ves a **Clientes**, selecciona la clienta i obre la pestanya **Compte**, o prem la caixa del deute. Hi veuràs el saldo, el límit, els moviments i l'acció d'imprimir l'extracte.

Imprimir un extracte recarrega abans el compte, inclosos els cobraments o les devolucions desats per una altra caixa des que el vas obrir. Si falla la lectura, no s'imprimeix res; torna a obrir el compte i reintenta-ho.

Si ja tens una venda oberta amb la clienta seleccionada, prem el botó de la clienta i tria **Veure la fitxa de la clienta**. La barra **Torna a la venda** conserva el context de la venda; prem-la per recuperar el mateix tiquet amb els articles i la clienta. Si una altra caixa l'ha agafat, el TPV t'avisa.

L'altra acció, **Treure la clienta de la venda**, només desvincula la clienta d'aquest tiquet: no n'elimina la fitxa ni els articles. Per canviar de clienta, treu l'actual i torna a prémer el botó de clienta per cercar-ne una altra. Tancar el diàleg o prémer `Esc` no modifica la venda.

Si una altra caixa modifica la venda i la torna a aparcar, Torna a la venda rebutja la versió modificada. Entra a Vendes i revisa-la a la llista de tiquets aparcats abans de continuar. Si no es poden recarregar les dades de la clienta, es conserva el context original per reintentar-ho.

Mentre es carrega el client demanat des de Vendes, les accions del compte no estan disponibles: no es pot imprimir ni cobrar el compte anterior. Si hi ha canvis pendents del client que ajornen la petició, desa'ls o cancel·la'ls. Seleccionar explícitament un client de la llista abandona la petició.

Després d'un error de càrrega, torna a seleccionar el client de la llista. Si un refresc o filtre exclou el client seleccionat, el detall es buida en lloc d'obrir automàticament un altre compte; selecciona explícitament el client següent.

En el mode de tiquets Simple, entrar normalment a Vendes també recupera l'esborrany. Si inicies una venda nova o surts de la sessió de l'operador, es demana confirmació abans de descartar-ne els articles; cancel·la per conservar l'esborrany.

Si **Torna a la venda** falla en mode Simple, **Recupera articles sense client** ofereix una confirmació separada. Recupera els articles sense dades antigues del client i no cobra res ni modifica cap compte. S'apliquen els impostos actuals sense client: revisa el total i torna a seleccionar un client si cal. Cancel·lar conserva l'esborrany original per reintentar-ho. Aquesta recuperació no desvincula els tiquets aparcats compartits.

El retorn normal també comprova els impostos actuals abans de recuperar una venda aparcada. Si han canviat, es conserven la venda aparcada i el context original per revisar-los.

Els moviments mostren la data `dd/MM/aaaa`, el tiquet `#número` o `Rnúmero` en una devolució, l'import i el saldo. **Pagat** indica que el deute d'aquella venda està cobert; **Pendent** mostra el que encara queda. En cobraments i devolucions, l'estat pot quedar buit.

## Cobrar tot o part del deute

Les captures utilitzen només dades fictícies.

![Cobrament integrat amb efectiu](../../assets/account-screen/ca-collection.png)

1. Des del compte, prem **Cobrar o retornar**. Si té diversos tiquets pendents, tria'n un pel número, la data i l'import pendent, i prem **Cobrar o retornar**. D'entrada no n'hi ha cap de seleccionat. Si només en té un, s'obre directament. El cobrament ocupa la pantalla, sense obrir una altra finestra.
2. No marquis cap peça com **Torna** si només vols cobrar.
3. A **Paga ara**, deixa l'import complet o escriu directament el que paga avui. El teclat escriu al camp amb la vora fosca; toca el camp per activar-lo.
4. Tria **Efectiu**, **Targeta**, **Val extern** o **Val**, segons els permisos del perfil. Valida **Val extern** amb l'emissor abans de registrar-lo. **Val** és un val regal emès pel TPV i requereix el codi.
5. Amb efectiu, deixa **Efectiu rebut** buit si paga just o introdueix els diners rebuts i comprova **Canvi a tornar**. Un import rebut inferior al cobrament impedeix confirmar i mostra el motiu.
6. Revisa **Quedarà al tiquet** i prem **Cobra [import]**.

**Exemple:** Amb un deute de 200 €, cobrar 20 € sense marcar peces deixa 180 €. Escriu **20** a **Paga ara**, no a **Efectiu rebut**.

Tots els imports i les peces de la pantalla de cobrament corresponen al tiquet triat.
Per exemple, amb un tiquet de 40 € i un de 60 €, triar i cobrar el de 60 € deixa
pendent el de 40 €. Els cobraments parcials també queden assignats al tiquet triat,
fins i tot després de tornar a obrir el compte. Per treballar amb un altre tiquet,
torna al compte i obre de nou **Cobrar o retornar**.

Els cobraments antics conserven el repartiment anterior: primer les devolucions
vinculades i després els tiquets més antics. L'actualització no suposa quin tiquet
volia cobrar l'operadora en el passat.

## Cobrar només una part del deute

Segueix els mateixos passos de cobrament, però substitueix **Paga ara** per l'import que paga avui. Revisa **Quedarà al tiquet** abans de confirmar. **Efectiu rebut** només indica els diners lliurats per calcular el canvi, no l'import del cobrament parcial.

Amb un **Val** emès pel TPV, escriu o escaneja el **Codi del val** i posa a **Paga ara** l'import que vols bescanviar. En confirmar es comprova el saldo actual; si és insuficient, es mostra el saldo disponible i no es desa res. El saldo restant del val es pot fer servir més endavant. **Val extern** és un mitjà diferent, que es bescanvia amb l'emissor; no consumeix cap val regal del TPV.

**Conciliació del val extern:** el TPV no contacta amb l'emissor, no desa la referència del bescanvi ni l'anul·la automàticament. Abans de bescanviar-lo, conserva la referència o el rebut fora del TPV, amb el client, l'import, la data/hora i la caixa. Després de desar, afegeix-hi el número de rebut del TPV. Si el desament falla, es cancel·la o s'interromp, **atura't: no tornis a bescanviar-lo ni reobris i reintentis a cegues**. Amb supervisió, compara la referència als registres de l'emissor amb els moviments i rebuts del compte. Si existeix el rebut del TPV, no tornis a cobrar. Si no, comprova l'estat amb l'emissor: anul·la'l només si l'emissor ho admet i ho confirma, o fes servir el bescanvi existent una sola vegada quan supervisió confirmi que encara no s'ha registrat. Si hi ha dubtes, deixa l'operació pendent de conciliació. Reobrir no concilia el bescanvi.

![Cobrament amb el codi d'un val regal del TPV](../../assets/account-screen/ca-paper-voucher.png)

### Combinar mitjans en un sol rebut

1. Tria el primer mitjà i escriu-ne la part a **Paga ara**, amb el codi del val o l'efectiu rebut quan pertoqui.
2. Prem **Afegeix pagament**. Només prepares la part: no es modifica el saldo del val ni el deute, ni es demana cap operació al terminal bancari.
3. Tria el mitjà i l'import següents. Repeteix **Afegeix pagament** per preparar més parts; **Desfés l'últim** torna l'última part preparada a l'editor.
4. Revisa els totals preparats i la part actual abans de confirmar. Totes les parts i les devolucions es desen en una única transacció. L'autorització i l'operació amb targeta només es demanen en la confirmació final.

![Cobrament mixt preparat amb una sola confirmació final](../../assets/account-screen/ca-mixed.png)

![Cobrament amb val extern](../../assets/account-screen/ca-voucher.png)

![Cobrament sense permís de devolució](../../assets/account-screen/ca-no-return-permission.png)

En una sessió de caixa es demana l'autorització de supervisió en confirmar. Amb targeta, completa l'operació al terminal extern quan el TPV ho indiqui i després confirma-la; el TPV no es comunica amb el banc. Si no pots cobrar, el motiu apareix al costat de la confirmació. En mode administració, entra al mode de venda; si falta un venedor, selecciona'l a Vendes.

## Retornar peces i cobrar la resta

1. Prem **Cobrar o retornar** i, si hi ha diversos tiquets pendents, tria el que conté les peces retornades.
2. Les línies d'una sola unitat tenen el selector **Es queda | Torna**. L'opció fosca està seleccionada; **Es queda** és el valor inicial. Tria **Torna** només per a les peces que retorna. Per defecte retorna la unitat sencera; si només en retorna una fracció, edita la quantitat que apareix a sota. Per a línies amb diverses unitats o una quantitat fraccionària, utilitza els controls del pas següent.
3. Si una línia conté diverses unitats o una quantitat fraccionària, utilitza **− / +** o toca la quantitat i escriu-la amb el teclat. Comprova **Torna n de total**; també s'admeten decimals, com ara `0,25`.
4. Revisa **Valor retornat** i **Per pagar**. **Paga ara** s'actualitza amb el deute restant.
5. Si encara queda deute, pots triar **Ho paga tot**, **Avui no paga** o escriure un altre import.
6. Tria el mitjà de pagament i prem **Desa la devolució** o **Desa la devolució i cobra [import]**, segons el resum.

**Exemple:** Deute de 200 €, retorn de 150 € i cobrament de 50 €: el compte queda a zero i les peces tornen a l'estoc.

![Selecció d'una peça que torna i cobrament de la resta](../../assets/account-screen/ca-return.png)

Sense permís de devolució, la llista de peces no apareix, però es pot cobrar segons els permisos del perfil. Per revisar un tiquet original o fer una devolució fora d'aquest flux, consulta [devolucions i correccions](devolucio-o-edicio.md).

Un cobrament sense devolucions requereix el permís del mitjà triat i l'aprovació de supervisió en una sessió de caixa, però no el permís de completar vendes. Les devolucions mantenen els permisos addicionals de venda completa i devolució de rebuts.

Cobrar o retornar també requereix permís per obrir Vendes o correcció de rebuts. L'accés només a Clients permet consultar el compte i imprimir-ne l'extracte, però no autoritza cobraments.

L'accés només a l'historial de rebuts no és autoritat de correcció: aquesta via també requereix permís per editar o retornar un rebut.

Aquest permís de pantalla és el requisit de cobrament a Clients: un cobrador autoritzat per corregir rebuts no necessita tenir un rebut corregible obert. El cobrament manté les comprovacions transaccionals del compte i la sessió de caixa, els permisos del mitjà, el venedor i la supervisió; no corregeix cap rebut.

L'accés directe al compte és de Vendes normals, no de correcció de rebuts. Acaba o cancel·la una correcció pendent abans d'obrir Clients per separat.

## Retornar més valor del deute pendent

Si les peces marcades superen **el pendent del tiquet triat**, **Paga ara** queda a zero i s'ofereix retornar l'excés amb **Val** —opció inicial—, efectiu o targeta, segons els permisos. L'excés no redueix el deute d'un altre tiquet.

**Exemple:** Deute de 30 € i peces retornades per valor de 50 €: el compte queda a zero i es retornen 20 € pel mitjà triat. Entrega el rebut; si has emès un val regal, hi trobaràs el codi.

![Devolució amb excés i val preseleccionat](../../assets/account-screen/ca-excess.png)

## Després de confirmar

El TPV torna al compte amb el saldo i els moviments actualitzats. **‹ Compte de [nom]** permet tornar enrere sense desar abans de confirmar. Si el compte o les peces han canviat en una altra caixa, torna a obrir l'operació i revisa els imports.

Si la impressió falla després de desar, no repeteixis el cobrament ni la devolució. Comprova els moviments i imprimeix l'extracte del compte com a resum. Els rebuts de venda i devolució es poden reimprimir des de l'historial; l'extracte no és una còpia del rebut original del cobrament.

## Comprovar l'efecte a la caixa

| Moviment | Deute del compte | Efectiu real a la caixa |
| --- | ---: | ---: |
| Venda de 200 € a compte | 200 € | 0 € |
| Devolució de 150 € al compte | 50 € | 0 € |
| Cobrament de 50 € en efectiu | 0 € | 50 € |

Una devolució al compte o un val per l'excés no és una sortida d'efectiu. Els cobraments i les devolucions en efectiu sí que modifiquen el calaix. Consulta [el tancament i la consulta de caixa](tancament-de-caixa.md).

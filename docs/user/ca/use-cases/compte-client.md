# Vendre a compte, acceptar devolucions i cobrar el saldo

> **Estat de la versió:** Aquest flux està disponible a les compilacions de desenvolupament de `main` i està previst per a la pròxima versió distribuïda. La versió publicada 3.2.0 encara no inclou **Reduir deute**. Les captures i els exemples següents provenen de la versió de desenvolupament verificada.

**Situació:** Una clienta s'endú articles a compte, en retorna alguns o paga tot o part del que deu.

La clienta té un únic saldo de compte. Una venda a compte l'augmenta; una devolució al compte o un cobrament el redueix. Els pagaments redueixen el compte, sense assignar-se a un tiquet concret. Aquest saldo és independent dels vals regal i del carnet de fidelització en paper.

Les captures utilitzen la interfície en català i dades fictícies de prova. Els mètodes de pagament formen una única columna vertical a l'esquerra; el mètode seleccionat apareix a la dreta.

## Vendre articles a compte

1. [Selecciona la clienta](client-al-tiquet.md) abans d'acabar la venda.
2. Escaneja o afegeix els articles i comprova les quantitats i el total.
3. Prem **Igual** per obrir el pagament.
4. Escull **A compte** a la llista de mètodes. Revisa la clienta, el deute actual i el deute màxim. Si el límit impedeix la venda, demana que una supervisora el revisi.
5. Prem **Confirma pagament** per desar la venda a compte.

**Exemple:** Quatre articles de 50 € formen una venda de 200 €. La clienta deu 200 € i encara no s'ha cobrat cap efectiu.

![Venda de 200 € a compte, amb el deute màxim i el saldo actual de la clienta](../../assets/credit-account/sale-on-account.png)

## Retornar articles i reduir el deute

1. Obre **Edició de vendes** i selecciona el tiquet original.
2. Prem **Retorna** i obtén l'autorització de supervisió quan es demani.
3. A la taula inferior, selecciona cada article retornat i utilitza **Retorna'n un**, **Retorna la línia** o **Retorna-ho tot**. La taula superior conté els articles que estàs retornant: comprova les quantitats i el total negatiu.
4. Prem **Igual**. Escull **Reduir deute**. Ja queda seleccionat si la venda original incloïa un pagament a compte.
5. Revisa **Deute després de la devolució** i prem **Confirma pagament**.
6. Entrega el rebut de devolució a la clienta. Hi surt el saldo posterior a la devolució; una reimpressió conserva aquest mateix saldo històric.

**Exemple:** Retornar 150 € de la venda de 200 € deixa un deute de 50 €. No surt efectiu de la caixa.

![Reduir deute preseleccionat per a una devolució de 150 €, amb 50 € pendents](../../assets/credit-account/reduce-account.png)

![Rebut amb la reducció de 150 € i els 50 € de deute pendent](../../assets/credit-account/refund-balance.png)

**Reduir deute** només apareix si el tiquet té una clienta amb deute superior a zero. Si no hi ha clienta o ja no queda deute, utilitza la devolució habitual amb val, efectiu o targeta. En una venda ordinària, el val continua sent el mètode de devolució per defecte. Consulta [les devolucions i correccions de tiquets](devolucio-o-edicio.md).

## Cobrar tot el saldo pendent

1. A la pantalla de venda, selecciona la clienta i obre'n la fitxa des del xip de clienta.
2. Revisa el **Deute** i prem **Paga el deute**.
3. Obtén l'autorització de supervisió quan es demani.
4. Selecciona el mètode de pagament. Si és efectiu, introdueix a **Lliurat** l'import rebut i comprova el canvi.
5. Prem **Confirma pagament** i revisa el deute actualitzat a la fitxa.

**Exemple:** Després de la devolució de 150 €, cobrar els 50 € restants deixa el deute a zero.

![Fitxa de la clienta amb deute zero després de cobrar els 50 € pendents](../../assets/credit-account/account-settled.png)

## Cobrar només una part del deute

La mateixa acció **Paga el deute** accepta un pagament parcial; no cal una pantalla diferent.

1. Obre la fitxa de la clienta i comprova que deu 50 €.
2. Prem **Paga el deute** i completa l'autorització de supervisió quan es demani.
3. Escull **Efectiu** i escriu **20** a **Lliurat**.
4. Prem directament **Confirma pagament**, o Enter des del camp de l'import, per acabar aquest cobrament de 20 €.
5. Comprova que a la fitxa ara queden 30 € de deute.

![Introducció de 20 € per cobrar només una part dels 50 € de deute](../../assets/credit-account/partial-payment.png)

![Fitxa després del cobrament parcial, amb 30 € encara pendents](../../assets/credit-account/partial-balance.png)

L'acció d'afegir un pagament parcial serveix per combinar diversos mètodes dins del mateix cobrament. Utilitza-la si vols afegir un altre mètode abans de confirmar, com explica el [pagament mixt](pagament-mixt.md). Confirma directament si avui la clienta només paga 20 €.

## Retornar més valor del deute pendent

La reducció del deute no pot generar un saldo negatiu a favor de la clienta. L'excés s'ha de retornar per separat.

1. Inicia la devolució i escull **Reduir deute**.
2. Revisa l'import que reduirà el deute i el saldo resultant de zero.
3. Prem l'acció que aplica aquesta reducció i retorna la resta.
4. El selector torna als mètodes habituals, amb **Val** preseleccionat. Comprova **Restant**; escull efectiu o targeta si és el mètode acordat amb la clienta.
5. Prem **Confirma pagament**. Si retornes amb val, entrega el rebut amb el codi del nou val.

**Exemple:** La clienta deu 30 € i retorna articles per valor de 50 €. Aplica 30 € al compte i retorna els 20 € restants amb un val. El compte queda a zero.

![Després d'aplicar els 30 € al compte, queden 20 € per retornar amb val](../../assets/credit-account/voucher-remainder.png)

![Rebut amb la reducció de 30 €, el codi del val de 20 € i el deute a zero](../../assets/credit-account/refund-voucher.png)

**Desfés l'últim pagament** queda disponible després d'aplicar la primera part si has de corregir el repartiment. Si una altra caixa modifica el compte abans de desar la devolució, torna a obrir el selector i revisa el deute actual i el repartiment.

## Comprovar l'efecte a la caixa

| Moviment | Deute del compte | Efectiu real a la caixa |
| --- | ---: | ---: |
| Venda de 200 € a compte | 200 € | 0 € |
| Devolució de 150 € al compte | 50 € | 0 € |
| Cobrament de 50 € en efectiu | 0 € | 50 € |

Una devolució al compte no és una sortida d'efectiu. Emetre un val per l'excés tampoc ho és. Els cobraments en efectiu i les devolucions acordades en efectiu sí que modifiquen el saldo real del calaix. Consulta [el tancament i la consulta de caixa](tancament-de-caixa.md).

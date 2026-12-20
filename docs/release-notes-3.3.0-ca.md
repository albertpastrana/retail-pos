# Retail POS 3.3.0

**Retorna articles al compte del client. Liquida una visita des d’un sol lloc. Obre Retail POS com una app de Mac.**

Retail POS 3.3.0 connecta les vendes a compte, les devolucions i els cobraments, aclareix el tancament de caixa i afegeix una aplicació nativa de macOS al costat dels paquets portables. Les notes de versió estan disponibles sense connexió en anglès, català i castellà.

## Retorna articles sense pagar el deute en efectiu

Tria **Reduir compte** quan un client amb deute retorna articles. L’opció queda preseleccionada si la venda original incloïa un pagament a compte. Una devolució de 150 € al compte sobre un deute de 200 € deixa 50 € pendents, sense treure efectiu de la caixa.

La reducció del compte no pot generar un saldo a favor del client. Si la devolució supera el deute pendent, redueix-lo fins a zero i retorna l’excés per separat, amb el val preseleccionat i les opcions d’efectiu o targeta segons els permisos. El tiquet de devolució i les reimpressions conserven el saldo del compte en el moment de la devolució.

## Consulta el compte i liquida una visita

La pestanya **Compte** de la fitxa del client mostra el saldo, el límit de deute i els moviments, amb saldos acumulats i vendes a compte pagades o pendents. Cobra tot el deute o només una part, consulta el saldo que quedarà i imprimeix un rebut de cobrament o un extracte del compte. Els pagaments redueixen el saldo global del compte; no s’assignen a tiquets concrets. Si el saldo desat i la suma dels moviments no coincideixen, s’informa de la discrepància sense corregir-la silenciosament.

Des de **Liquidar visita**, revisa els articles pendents, tria les quantitats que es retornen i cobra tot el saldo restant, una part o res. Per defecte, els articles es conserven. Les devolucions vinculades a cada venda i el cobrament opcional es desen conjuntament: si l’operació falla, no queda una part de la visita registrada. Les devolucions reposen l’estoc pel circuit habitual i la pantalla també gestiona les que superen el deute.

Es mantenen els permisos i l’autorització de supervisió. Abans de desar es tornen a comprovar el saldo i els articles pendents; si una altra caixa els ha canviat, actualitza les dades i revisa l’operació. Els cobraments i les devolucions amb targeta es fan al terminal bancari independent i es registren al TPV; no es processen mitjançant una connexió bancària integrada.

## Tanca la caixa amb xifres més clares

La pantalla de tancament renovada separa la informació dels pagaments de l’efectiu del calaix i mostra més clarament quan encara no hi ha cap sessió oberta. Les vendes i les devolucions a compte no es compten com a entrades o sortides d’efectiu; els cobraments i les devolucions reals en efectiu, sí.

Les devolucions, els canvis i les correccions de tiquets també tracten de manera més coherent els descomptes originals, els imports de fidelització, les devolucions vinculades i les sessions de caixa tancades. Les bases de vendes per categoria es compten una sola vegada quan un tiquet té impostos compostos.

## Tria categories i aplica el preu que has introduït

Els filtres de gestió de productes, el cercador de productes de vendes i l’editor de categories per lots fan servir el selector jeràrquic de categories. La cerca es limita al nivell de categoria actual. Pots esborrar el filtre per mostrar totes les categories, i seleccionar una categoria pare n’inclou les descendents. L’assignació per lots manté una opció independent per no fer canvis i permet triar una categoria pare.

Els canvis manuals de preu per lots tenen prioritat sobre les regles de preu de marca. Els preus fixos, els canvis percentuals i els ajustos absoluts també s’apliquen als productes amb preu reglat, fins i tot si alhora se’n canvia la categoria. Es mantenen la previsualització, la gestió de conflictes i l’opció de desfer.

## Instal·la una aplicació nativa de Mac

Els Mac Intel i Apple Silicon disposen de DMG específics per a cada arquitectura amb **Retail POS.app**. Obre la imatge de disc, copia l’app a Aplicacions i inicia-la des del Finder o el Dock. Inclou Java 21: no cal instal·lar Java per separat ni fer servir cap ordre de terminal per executar-la. Es mantenen els paquets portables per a Windows, Linux i les dues arquitectures de Mac, també amb Java 21 inclòs.

**L’app de macOS no està signada ni notaritzada.** No és una distribució aprovada amb Developer ID i Gatekeeper pot bloquejar una còpia descarregada. La verificació del llançador natiu no acredita l’acceptació de Gatekeeper.

Per actualitzar l’app nativa, fes servir l’avís de versió o la pàgina de descàrrega, surt de Retail POS i substitueix tota l’app amb el nou DMG. Aquest format no ofereix l’actualitzador per substitució de paquets portables. La configuració i les bases de dades continuen sent externes; els registres de l’app nativa són a `~/Library/Logs/Retail POS/`.

## Actualització des de la 3.2.0

Fes una còpia de seguretat de la base de dades de la botiga abans d’instal·lar l’actualització i coordina-la entre tots els terminals que la comparteixen. Aquesta versió afegeix la migració **V64**, que desa la venda original de les noves devolucions vinculades a Derby, MySQL i PostgreSQL. Les devolucions històriques mantenen buit el vincle amb la venda original; no es reconstrueix automàticament.

Conserva l’aplicació anterior juntament amb la còpia de seguretat prèvia per poder tornar enrere. Restaurar aquesta còpia elimina de la base de dades restaurada les vendes i altres operacions registrades després de fer-la. Atura tots els terminals i altres processos que escriguin a la base de dades abans de preservar una còpia de l’estat actual, i mantén-los aturats fins que s’hagi acabat la restauració. Fes servir la còpia preservada per conciliar les operacions posteriors a l’actualització que calgui conservar.

# Retail POS 3.6.1

**Obre Reposició sense bloquejos i mantén visible el filtre seleccionat.**

Retail POS 3.6.1 corregeix un error recursiu del layout de Swing que podia bloquejar Reposició / Comandes de clients amb un StackOverflowError. Els filtres d’estat seleccionats continuen visibles en obrir la pantalla o canviar-ne la mida.

## Inclou les millores de la 3.6.0

La release 3.6.0 no es va publicar. Si actualitzes des de la 3.5.0, també tindràs:

- Comptes integrats a Clients: saldos, moviments, extractes actualitzats, cobraments i devolucions, pagaments combinats amb vals del TPV i retorn a la mateixa venda.
- Passar al tiquet per a comandes de clients rebudes, en mode de venda Estàndard/compartit i amb permisos de Venda i Reposició.
- Comandes de clients coincidents durant la revisió de recepcions, un missatge compartit de WhatsApp configurable i registre explícit d’avisos independent del lliurament. Obrir WhatsApp no envia automàticament ni marca la comanda com a avisada.
- Reposició activa separada de l’historial, cerques de text conservades i notes/noms de clients opcionals a les exportacions, desmarcats per defecte.
- Cerca i creació de clients més fàcil, accions de clients i cancel·lació més clares, edició manual de famílies de producte, exclusions d’estadístiques i correccions dels avisos de codis de barres.
- Renderitzat Java2D Metal desactivat a macOS per evitar problemes de visualització.

L’entrada 3.6.0 de l’historial inclòs descriu aquests fluxos amb més detall.

## Precaucions d’actualització

Fes una còpia de seguretat de la base de dades de la botiga abans d’actualitzar. Des de la 3.5.0 s’apliquen automàticament **V66** (exclusió d’estadístiques de producte) i **V67** (dades dels avisos de comandes de clients). No hi ha migracions addicionals respecte de la 3.6.0.

Actualitza totes les caixes que comparteixen la cua de vendes abans d’utilitzar la recollida de comandes. Les comandes queden lliurades en passar-les al tiquet, no en cobrar; eliminar línies o cancel·lar la venda no les torna a obrir. Els productes no resolts s’han d’afegir manualment i porten recordatoris desats.

Abans de tornar a una versió anterior, resol tots els esborranys de recollida buits i totes les recollides amb recordatoris d’entrada manual: les versions antigues no poden mostrar aquests traspassos. No barregis versions en aquest flux ni facis servir una aplicació antiga amb la base de dades actualitzada sense un pla de restauració provat.

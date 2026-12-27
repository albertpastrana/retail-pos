# Retail POS 3.6.0

**Gestiona els comptes de clients, la recollida de comandes i els avisos d’arribada en un mateix flux.**

Retail POS 3.6.0 integra els comptes a Clients, passa les comandes rebudes a la venda i ajuda a revisar i avisar els clients quan arriba mercaderia.

## Cobra i gestiona devolucions des del compte

Obre la pestanya Compte a Clients per veure el saldo, el límit de crèdit i els moviments, imprimir un extracte actualitzat i cobrar o retornar articles sense encadenar diàlegs. Els cobraments admeten combinar formes de pagament, inclosos els vals emesos pel TPV. Des de Venda pots obrir el compte del client assignat i tornar a la mateixa venda sense perdre’n el contingut.

La cerca de clients també trasllada el telèfon cercat a la creació d’una clienta nova. Les accions de clients i els botons de cancel·lació tenen un ordre més clar i coherent.

## Passa les comandes rebudes al tiquet

Fes servir Passar al tiquet a la fitxa del client per portar les comandes rebudes pendents de recollir a una venda amb el client assignat. Si la venda actual no té client, conserva les seves línies; si ja en té, es manté separada. Cal el mode de venda Estàndard/compartit i permisos de Venda i Reposició.

Les comandes queden lliurades en transferir-les, no en cobrar: eliminar línies o cancel·lar la venda no les torna a obrir. Si no es pot resoldre un producte, es mostra un avís i es desa un recordatori per afegir-lo manualment, sense inventar-ne el preu.

## Revisa les arribades i avisa els clients

La revisió d’una recepció de mercaderia mostra les comandes de clients coincidents abans de confirmar. Pots obrir WhatsApp amb un missatge compartit editable a Configuració i marcar explícitament com a avisades les comandes cobertes. La confirmació desa conjuntament l’estoc, l’estat rebut i els avisos seleccionats; cancel·lar no desa cap d’aquests canvis.

Obrir WhatsApp no envia cap missatge automàticament ni marca la comanda com a avisada. L’avís és independent del lliurament, registra l’operador i l’hora i disposa d’un filtre de pendents d’avisar. La recepció manual d’una comanda de client també ofereix WhatsApp.

## Mantén clara la reposició i les dades de producte

- Separa la reposició activa de l’historial completat i conserva la cerca de text en canviar d’estat.
- Inclou opcionalment notes i noms de clients a les exportacions de reposició impreses, de text i de WhatsApp. Les dues opcions comencen desmarcades; revisa la previsualització abans de compartir.
- Edita manualment la família d’un producte i conserva els buidatges explícits.
- Exclou productes seleccionats de les estadístiques de venda per producte, també en períodes històrics, sense alterar tiquets, estoc, pagaments ni totals globals de vendes.
- Mantén l’avís de codi desconegut sota el camp d’entrada i ofereix la cerca alternativa al catàleg només quan coincideix el codi de barres.
- Desactiva el renderitzat Java2D Metal a macOS per evitar problemes de visualització.

## Actualització des de la 3.5.0

Fes una còpia de seguretat de la base de dades de la botiga abans d’actualitzar. Aquesta versió aplica automàticament les migracions **V66** (exclusió d’estadístiques de producte) i **V67** (dades dels avisos de comandes de clients).

Actualitza totes les caixes que comparteixen la cua de vendes abans d’utilitzar el nou flux de recollida. Abans de tornar a una versió anterior, resol tots els esborranys de recollida buits i totes les recollides amb recordatoris d’entrada manual: les versions antigues no poden mostrar aquests traspassos. No barregis versions en aquest flux ni assumeixis que una aplicació antiga pot fer servir la base de dades actualitzada sense un pla de restauració provat.

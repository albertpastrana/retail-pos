# Retail POS 3.6.2

**Retorna els articles al preu original i conserva els emojis dels missatges de WhatsApp.**

Retail POS 3.6.2 corregeix els imports de devolució dels articles i el traspàs dels missatges preomplerts de WhatsApp.

## Conserva el preu original dels articles en les devolucions

Les devolucions des de l’historial de vendes, els canvis i les devolucions del compte de client fan servir els preus i els descomptes de línia del tiquet original. Els descomptes globals i els bescanvis de victorines separats ja no es prorrategen en el preu dels articles retornats, tampoc en devolucions parcials o successives.

Per exemple, un article venut a 29,95 € es retorna a 29,95 € encara que el tiquet també inclogui un bescanvi separat de victorines. Les línies de descompte independents no es reverteixen automàticament. Es mantenen els límits de quantitat, els vincles amb les línies originals i la validació del pagament.

Només canvia el càlcul de les devolucions noves: les vendes i devolucions ja desades no es reescriuen.

## Conserva els emojis de WhatsApp

Els missatges preomplerts de recollida obren directament l’adreça de WhatsApp, evitant una redirecció de l’enllaç curt que podia substituir emojis vàlids per caràcters de substitució. Es conserven els accents, els salts de línia i la resta de text Unicode.

Els enllaços de contacte genèrics no canvien. Obrir WhatsApp no envia automàticament ni marca la comanda com a avisada. La representació dels emojis al camp de configuració del TPV no canvia.

## Actualització des de la 3.6.1

Fes una còpia de seguretat de la base de dades de la botiga abans d’actualitzar. Aquest pedaç no afegeix migracions de base de dades ni correccions automàtiques dels tiquets històrics.

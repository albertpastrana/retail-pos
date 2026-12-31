# Retail POS 3.7.0

**Comptabilitza els productes rebuts i deixa els codis desconeguts pendents al mateix albarà.**

Retail POS 3.7.0 afegeix recepcions parcials de mercaderia, facilita canviar de proveïdor i permet cercar clients sense distingir accents.

## Comptabilitza una recepció per parts

Quan una entrega conté productes coneguts i codis desconeguts, confirma les línies conegudes sense esperar a donar d’alta tots els productes. Només aquestes línies actualitzen l’estoc i el diari d’estoc, i es retiren de la recepció oberta després de comptabilitzar-les.

Els codis desconeguts i les seves quantitats queden pendents a la mateixa recepció oberta. Dona d’alta els productes al catàleg, resol les línies pendents i comptabilitza la resta més endavant, sense tornar a comptabilitzar les línies anteriors. No es pot comptabilitzar una recepció que només contingui productes desconeguts.

La pantalla de revisió explica què queda pendent i es manté oberta després d’una comptabilització parcial. La gestió de comandes de clients i dels avisos explícits es continua aplicant als productes que s’han rebut realment.

## Canvia el proveïdor d’una sol·licitud demanada

A Administració → Reposició, fes servir Canviar proveïdor en una sol·licitud ja demanada quan el proveïdor inicial no la pugui servir. Si no té proveïdor, l’acció indica Assignar proveïdor. El canvi conserva l’estat, el client, la nota i la identitat de la sol·licitud.

L’historial de sol·licituds rebudes i lliurades continua protegit. L’assignació massiva de proveïdor continua limitada a les sol·licituds pendents.

## Troba més fàcilment la recepció de mercaderia i els clients

- La pantalla inicial d’administració presenta el flux habitual del catàleg com a Gestió de productes i estoc, amb indicacions sobre productes, preus i mercaderia rebuda.
- La recepció de mercaderia apareix com un flux propi que es pot cercar dins d’Estoc, respectant els permisos d’accés existents.
- Reposició i comandes té una icona de llista amb pinça a la barra lateral, diferent de la caixa del catàleg, tant al menú desplegat com al compacte.
- La cerca de noms a Clients i al cercador compartit ignora accents i majúscules. Les consultes amb accent o sense troben els mateixos noms, sense modificar els noms desats, la cerca per telèfon, els filtres d’actius/deute ni l’ordre dels resultats.

## Actualització des de la 3.6.2

Fes una còpia de seguretat de la base de dades de la botiga abans d’actualitzar. Aquesta versió no afegeix migracions de base de dades.

Després de comptabilitzar parcialment una recepció, continua amb les línies que hi queden pendents en lloc de tornar a escanejar els productes ja comptabilitzats. L’estoc ja s’ha actualitzat amb aquestes línies.

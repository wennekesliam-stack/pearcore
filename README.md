# PearCore 1.1.0 | PearSMP

**Pluginbroncode, geen kant-en-klare .jar!** De .jar wordt gemaakt met Maven of via de meegeleverde GitHub Actions build. Java 21 aanbevolen voor de actuele Paper-server.

## GUI-menu
- `/pearsmp` of `/pmenu`: hoofdmenu met grote groene knoppen voor Homes, Auction House, Orders en Verkopen.
- `/homes`: paginamenu met groene bedjes; klik = teleporteren, shift-rechtsklik = home verwijderen. Nieuw homeslot via groene knop.
- `/orders`: eigen orders als items; klik door naar bevestiging voor annulering.
- `/ah`: verkoopaanbiedingen met koopbevestiging, paginapijlen.
- `/sellorder` zonder bedrag: menu waarin je met min- en plusknoppen de prijs instelt en met groen bevestigt. Houd itemstack in hoofdhand bij het openen EN bevestigen.
- `/sellorder 5000`: directe verkoop met prijs 5000.

## Functies
- /sethome [naam], /home [naam], /delhome [naam], /homes. Bij Essentials-commando-conflict: /psethome, /phome, /pdelhome, /phomes
- Reguliere speler: max 10 homes; staff met permissie `pearsmp.staff`: max 90.
- /sellorder <prijs>: zet de stack in je hand voor de aangegeven prijs te koop.
- /ah: blader door aanbiedingen en koop met Vault-economie.
- /orders: lijst met eigen actieve aanbiedingen, annuleer met `/orders cancel <nummer>`.
- Item wordt bij het plaatsen direct uit inventaris gehaald, blijft veilig in `market.yml` tot verkoop of annulering. Geannuleerde aanbiedingen worden bij annulering in je inventaris teruggegeven, en bij een volle inventaris op de grond gedropt. Er is in deze versie nog geen automatische vervaldatum. 
- Alle data in YAML, kleuren per PearSMP-thema.
- **Let op:** bestaande Essentials-homes worden niet geïmporteerd; PearCore gebruikt eigen opslag.

## Bouwen
1. Upload uitgepakte bestanden naar een GitHub-repository.
2. Open **Actions → Build PearCore → Run workflow**.
3. Download artifact `PearCore-jar`, pak uit.
4. Plaats `PearCore-1.2.0.jar` in FalixNodes `plugins/`, installeer **Vault** plus een compatibele economy-plugin (voor geld). Start server opnieuw.
5. LuckPerms: `lp group staff permission set pearsmp.staff true` (vervang staff door jouw staffgroep). OP heeft standaard deze permissie.

Alternatief: `mvn clean package` op pc met Maven en JDK21.

## Aandachtspunten
- Full-serverbackup vooraf aanbevolen. Test market eerst met een testaccount en kleine bedragen.
- Prijzen zijn per stack en er is geen biedsysteem, alleen vaste verkoopprijzen.
- `/orders cancel <nummer>` werkt voor eigen listings in de getoonde volgorde.
- De plugin is bedoeld voor Paper/Spigot 1.21.x, niet getest op jouw live FalixNodes server.
- Veiligheidsinstellingen: items worden op de hoofdthread verwerkt, prijs en geldtransacties worden gecontroleerd, UI-clicks worden geblokkeerd waar nodig.
- Geen DonutSMP-assets of code gebruikt.

## Nieuw in 1.2: Sell & Home-instellingen
- `/sell` opent een GUI met 45 vakken. Pak een item met je cursor uit je inventaris en klik op een leeg vak in het menu. De groene knop verkoopt alles, de deur sluit af zonder verkoop en geeft je items terug. `/psell` werkt bij een `/sell`-conflict met Essentials.
- De verkoopwaarde wordt berekend op basis van **PearCore's eigen `/ah` aanbiedingsprijzen**, per item (mediaan uit minimaal 3 listings, 60% daarvan). Zonder voldoende aanbiedingen wordt een configureerbare basisprijs gebruikt. De invloed van de AH is begrensd op 50%-125% van de basisprijs tegen prijsmanipulatie. Dit leest **niet** de listings van andere auction-houseplugins.
- Basisprijzen staan in `plugins/PearCore/config.yml` onder `instant-sell.prices`. Pas deze prijzen aan aan jouw serverbalans voordat spelers echt kunnen verkopen.
- `/homes` -> klik een home -> je kunt teleporteren, hernoemen, een icon kiezen, of verwijderen. De iconenkiezer laat alle item-materialen met paginering zien.
- Ook beschikbaar: `/renamehome <oud> <nieuw>`, `/homeicon <home> <MATERIAL>` (bijv. `/homeicon base DIAMOND`).
- De home-menu's zijn eigen data; bestaande Essentials-homes worden niet automatisch overgenomen.

## Bestaande plugins: veilig opruimen
- Laat **Vault**, je economy-provider (bijv. EssentialsX), **PlaceholderAPI**, **TAB**, **LuckPerms** staan indien in gebruik.
- Als PearCore `/homes` en `/ah` volledig overneemt, schakel **alleen de overlappende home- en AH-plugins** uit. Maak vooraf backup. Dit geldt niet voor je RTP/plugin voor shards.
- Kies **precies een** KeyAll-plugin wanneer meerdere KeyAll-plugins hetzelfde doen. Bekijk eerst welke beloningen/configuratie je wilt behouden.
- Bij commandoconflict gebruik `/psell` en `/phomes`, `/phome`, `/psethome` of de volledige plugincommandosyntaxis `/pearcore:sell`.

**BELANGRIJK:** Dit is broncode, geen gebouwde jar. De code is hier niet op een echte Paper-server getest. Bouw via de meegeleverde GitHub Actions workflow en test eerst met een kopie van je server; voorkom geld/itemverlies door vóór livegang de sell-/AH-/homeacties te doorlopen.

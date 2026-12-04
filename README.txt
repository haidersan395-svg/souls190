SoulRevive + SoulTeams  (by _Nitozs0 base, teams addon)
Target: Paper 1.21.11 / Java 21

Two plugins - put BOTH jars in /plugins:
  SoulRevive/target/SoulRevive-1.1.0.jar   (updated: adds SoulReviveAttemptEvent + multi-item offerings)
  SoulTeams/target/SoulTeams-1.1.0.jar     (requires SoulRevive)

BUILD (from this folder):
  mvn clean package

TEAM COMMANDS
  /team create <name>
  /team invite <player>      (leader)
  /team accept
  /team leave
  /team disband              (leader)
  /team kick <player>        (leader)
  /team info [team]   /team list
  /team disable <player>     (op) player can no longer create OR join a team
  /team disable @a           (op) nobody can create or join a team
  /team enable <player|@a>   (op) undo

REVIVE RULE (SoulTeams/config.yml -> teammate-revive-mode)
  DOUBLE_COST (default): if a teammate of the dead player threw the head or the offering,
                         it needs 2x Heavy Core (1st death) / 2x Netherite Block (2nd death).
  BLOCKED:               teammates cannot revive each other.
  ALLOWED:               no change.
  Revival by players who are NOT on the dead player's team costs the normal amount.

NOT compiled or tested on a live server by the author of this addon.

----------------------------------------------------------------
SoulExtras  (3rd plugin, independent - does not need SoulTeams)
  SoulExtras/target/SoulExtras-1.1.0.jar
  /soulheart give [player] [amount]   (op)  gives the Soul Heart item (Heart of the Sea)
  Soul Heart: Strength 2, Resistance 2, Health Boost 2, no hunger. Edit SoulExtras/config.yml.
  Head lock: SoulRevive player heads stop sliding on the ground and cannot be put in
  chests / hoppers / item frames. They can still be picked up and thrown on the Soul Fire.

package forge.gamemodes.limited;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import forge.StaticData;
import forge.deck.DeckSection;
import forge.item.PaperCard;
import forge.localinstance.properties.ForgeConstants;
import forge.util.FileUtil;

/**
 * Everything needed to redo a booster draft: the packs as opened, the seed of the draft's own
 * random effects (Lore Seeker's extra pack and similar), and the human player's picks in order.
 * AI picks aren't stored: they're deterministic given the same packs and picks, as long as the
 * code and rankings haven't changed since the draft.
 *
 * Saved next to the draft decks as {@code <user dir>/draftreplays/<draft name>.txt}.
 */
public class DraftRecord {
    private static final String SEP = "|";

    /**
     * One human action: a pick (card + section, Cogwork Librarian used or not, and the names of the
     * cards in the pack it was picked from) or a skipped pick.
     */
    public static final class Pick {
        public final String cardName; // null for a skipped pick
        public final DeckSection section;
        public final boolean cogwork;
        public final List<String> pack; // sorted card names; null in recordings made before packs were stored

        Pick(String cardName, DeckSection section, boolean cogwork, List<String> pack) {
            this.cardName = cardName;
            this.section = section;
            this.cogwork = cogwork;
            this.pack = pack;
        }

        public boolean isSkip() {
            return cardName == null;
        }
    }

    private long seed;
    private String productName = "";
    private String cubeName = "";
    private int podSize;
    private String pickRule; // DraftOptions.DoublePick name; null in recordings made before it was stored
    private final List<List<PaperCard>> packs = new ArrayList<>();
    private final List<Pick> picks = new ArrayList<>();

    public DraftRecord(long seed) {
        this.seed = seed;
    }

    public long getSeed() { return seed; }
    public String getProductName() { return productName; }
    public String getCubeName() { return cubeName; }
    public int getPodSize() { return podSize; }
    public String getPickRule() { return pickRule; }

    void setPickRule(String pickRule) {
        this.pickRule = pickRule;
    }
    public List<List<PaperCard>> getPacks() { return packs; }
    public List<Pick> getPicks() { return picks; }

    void setDraftInfo(String productName, String cubeName, int podSize) {
        this.productName = productName == null ? "" : productName;
        this.cubeName = cubeName == null ? "" : cubeName;
        this.podSize = podSize;
    }

    void addPack(List<PaperCard> cards) {
        packs.add(new ArrayList<>(cards));
    }

    void addPick(PaperCard card, DeckSection section, boolean cogwork, List<PaperCard> pack) {
        picks.add(new Pick(card.getName(), section, cogwork, packNames(pack)));
    }

    void addSkip() {
        picks.add(new Pick(null, null, false, null));
    }

    /** Sorted card names: what's compared to tell whether a replayed pack is still the same pack. */
    static List<String> packNames(List<PaperCard> pack) {
        List<String> names = new ArrayList<>();
        for (PaperCard pc : pack) {
            names.add(pc.getName());
        }
        names.sort(String::compareTo);
        return names;
    }

    /** A fresh record for a replay: same seed; packs and picks are re-recorded as the replay is dealt and played. */
    DraftRecord copyWithoutPicks() {
        DraftRecord copy = new DraftRecord(seed);
        copy.setDraftInfo(productName, cubeName, podSize);
        copy.pickRule = pickRule;
        return copy;
    }

    // ---- persistence ----

    public static File fileFor(String draftName) {
        return new File(ForgeConstants.DRAFT_REPLAY_DIR, draftName.replaceAll("[\\\\/:*?\"<>|]", "_") + ".txt");
    }

    public static boolean exists(String draftName) {
        return fileFor(draftName).isFile();
    }

    public void save(String draftName) {
        save(fileFor(draftName));
    }

    public void save(File f) {
        List<String> lines = new ArrayList<>();
        lines.add("seed" + SEP + seed);
        lines.add("product" + SEP + productName);
        lines.add("cube" + SEP + cubeName);
        lines.add("pod" + SEP + podSize);
        if (pickRule != null) {
            lines.add("picks" + SEP + pickRule);
        }
        for (List<PaperCard> pack : packs) {
            StringBuilder sb = new StringBuilder("pack");
            for (PaperCard pc : pack) {
                sb.append(SEP).append(pc.getName()).append('#').append(pc.getEdition()).append('#').append(pc.getArtIndex());
            }
            lines.add(sb.toString());
        }
        for (Pick p : picks) {
            lines.add(p.isSkip() ? "skip" : "pick" + SEP + p.section.name() + SEP + p.cogwork + SEP + p.cardName
                    + (p.pack == null ? "" : SEP + String.join(SEP, p.pack)));
        }
        f.getParentFile().mkdirs();
        FileUtil.writeFile(f, lines);
    }

    public static DraftRecord load(String draftName) {
        return load(fileFor(draftName));
    }

    public static DraftRecord load(File f) {
        if (!f.isFile()) {
            return null;
        }
        DraftRecord r = new DraftRecord(0);
        for (String line : FileUtil.readFile(f)) {
            String[] parts = line.split("\\" + SEP, -1);
            switch (parts[0]) {
                case "seed": r.seed = Long.parseLong(parts[1]); break;
                case "product": r.productName = parts[1]; break;
                case "cube": r.cubeName = parts[1]; break;
                case "pod": r.podSize = Integer.parseInt(parts[1]); break;
                case "picks": r.pickRule = parts[1]; break;
                case "pack":
                    List<PaperCard> pack = new ArrayList<>();
                    for (int i = 1; i < parts.length; i++) {
                        PaperCard pc = resolve(parts[i]);
                        if (pc == null) {
                            return null; // a card no longer exists: can't replay this draft
                        }
                        pack.add(pc);
                    }
                    r.packs.add(pack);
                    break;
                case "pick":
                    List<String> pickedFrom = parts.length > 4 ? new ArrayList<>(java.util.Arrays.asList(parts).subList(4, parts.length)) : null;
                    r.picks.add(new Pick(parts[3], DeckSection.valueOf(parts[1]), Boolean.parseBoolean(parts[2]), pickedFrom));
                    break;
                case "skip": r.addSkip(); break;
                default: break;
            }
        }
        return r;
    }

    private static PaperCard resolve(String entry) {
        String[] f = entry.split("#");
        int art = f.length > 2 ? Integer.parseInt(f[2]) : 0;
        PaperCard pc = StaticData.instance().getCommonCards().getCard(f[0], f[1], art);
        if (pc == null) {
            pc = StaticData.instance().getVariantCards().getCard(f[0], f[1], art);
        }
        if (pc == null) {
            pc = StaticData.instance().getCommonCards().getCard(f[0]);
        }
        if (pc == null) {
            pc = StaticData.instance().getVariantCards().getCard(f[0]);
        }
        return pc;
    }
}

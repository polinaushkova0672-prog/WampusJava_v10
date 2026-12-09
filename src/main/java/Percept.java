public record Percept(boolean stench, boolean breeze, boolean glitter, boolean bump, boolean scream) {
    public String display() {
        return (stench ? "Stench" : "none") + ", " + (breeze ? "Breeze" : "none") + ", " +
            (glitter ? "Glitter" : "none") + ", " + (bump ? "Bump" : "none") + ", " +
            (scream ? "Scream" : "none");
    }
}

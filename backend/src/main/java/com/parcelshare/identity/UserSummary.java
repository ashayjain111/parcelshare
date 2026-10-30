package com.parcelshare.identity;

/**
 * What other users are allowed to see about someone: no email, no phone, and only a short name ("Priya S.").
 * Trips and profiles are public, so the surname stays private everywhere.
 */
public record UserSummary(Long id, String name, double ratingAvg, int ratingCount, int completedDeliveries,
                          int reliabilityPercent, boolean verifiedTraveller) {

    public static UserSummary of(AppUser u) {
        return new UserSummary(u.getId(), shortName(u.getFullName()), Math.round(u.ratingAvg() * 10.0) / 10.0,
                u.getRatingCount(), u.getCompletedDeliveries(), u.reliabilityPercent(),
                u.getTravellerVerification() == AppUser.Verification.APPROVED);
    }

    /** "Priya Singh" becomes "Priya S." */
    public static String shortName(String full) {
        String n = full == null ? "" : full.trim();
        if (n.isEmpty()) {
            return "A user";
        }
        String[] parts = n.split("[\\s]+");
        return parts.length == 1 ? parts[0] : parts[0] + " " + Character.toUpperCase(parts[parts.length - 1].charAt(0)) + ".";
    }
}

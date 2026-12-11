class UserProfileServices {
    constructor(){
        this.profiles = [];
        this.reports = [];
    }
    InfoProfile(userId, bio, avatarUrl) {
        if (!userId) return null;

        let profile = this.profiles.find(p => p.userId === userId);

        if (!profile) {
            profile = { userId, bio: "", avatarUrl: "" };
            this.profiles.push(profile);
        }

        profile.bio = bio || "This user has no bio.";
        profile.avatarUrl = avatarUrl || "default-avatar.png";

        return profile;
    }
    Report(userId, reason, details){
        if(!userId) return null;
        const report = {
            id: Date.now(),
            userId,
            reason,
            details,
            createdAt: new Date().toISOString(),
            status: "pending",
        };
        this.reports.push(report);
        return report;
    }
    DontRecommendUser(userId, blockedUserId) {
        if (!userId || !blockedUserId) return null;
        const userProfile = this.profiles.find(profile => profile.userId === userId);
        if (!userProfile) return null;
        if (!userProfile.blockedUsers) userProfile.blockedUsers = [];
        if (!userProfile.blockedUsers.includes(blockedUserId)) {
            userProfile.blockedUsers.push(blockedUserId);
        }
        return userProfile;
    }
    RecommendUser(userId, blockedUserId) {
        if (!userId || !blockedUserId) return null;
        const userProfile = this.profiles.find(profile => profile.userId === userId);
        if (!userProfile || !userProfile.blockedUsers) return null;
        userProfile.blockedUsers = userProfile.blockedUsers.filter(id => id !== blockedUserId);
        return userProfile;
    }
}
module.exports = UserProfileServices;
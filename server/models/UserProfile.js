class Profile {
    constructor(userId, bio, avatarUrl) {
        this.userId = userId;
        this.bio = bio;
        this.avatarUrl = avatarUrl;
    }
    static fromDB(row){
        return new Profile(row);
    }
    toDB() {
        return {
            userId: this.userId,
            bio: this.bio,
            avatarUrl: this.avatarUrl
        };
    }
    toJSON() {
        return {
            userId: this.userId,
            bio: this.bio,
            avatarUrl: this.avatarUrl
        };
    }
}
module.exports = Profile;
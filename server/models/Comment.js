class Comment {
    constructor(id, videoId, username, text, createdAt) {
        this.id = id;
        this.videoId = videoId;
        this.username = username;
        this.text = text;
        this.createdAt = createdAt;
    }
    static fromDB(row) {
        return new Comment(row);
    }
    toDB() {
        return {
            id: this.id,
            videoId: this.videoId,
            username: this.username,
            text: this.text,
            createdAt: this.createdAt
        };
    }
    toJSON() {
        return {
            id: this.id,
            videoId: this.videoId,
            username: this.username,
            text: this.text,
            createdAt: this.createdAt
        };
    }
}
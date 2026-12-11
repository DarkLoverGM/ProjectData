class Notification {
    constructor({ id, title, content, user_id, is_read = 0, created_at = new Date(), username = '', avatar = '' }) {
        this.id = id;
        this.title = title;
        this.content = content;
        this.user_id = user_id;
        this.is_read = is_read ? 1 : 0;
        this.created_at = created_at;
        this.username = username;
        this.avatar = avatar;
    }

    static fromDB(row) {
        return new Notification(row);
    }

    toDB() {
        return {
            id: this.id,
            title: this.title,
            content: this.content,
            user_id: this.user_id,
            is_read: this.is_read,
            created_at: this.created_at
        };
    }

    toJSON() {
        return {
            id: this.id,
            title: this.title,
            content: this.content,
            user_id: this.user_id,
            is_read: this.is_read,
            created_at: this.created_at,
            username: this.username,
            avatar: this.avatar
        };
    }
}

module.exports = Notification;

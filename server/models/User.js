const bcrypt = require("bcrypt");
class User {
    #password;

    constructor({ id, avatar, username, password, email, role}) {
        this.id = id;
        this.avatar = avatar || '';
        this.username = username;
        this.email = email;
        this.#password = password;
        this.role = role || 'user';
    }

    static fromDB(row) {
        return new User(row);
    }

    async comparePassword(inputPassword) {
        return await bcrypt.compare(inputPassword, this.#password);
    }

    toJSON() {
        return {
            id: this.id,
            avatar: this.avatar,
            username: this.username,
            email: this.email,
            role: this.role
        };
    }

    toDB() {
        return {
            id: this.id,
            avatar: this.avatar,
            username: this.username,
            email: this.email,
            password: this.#password,
            role: this.role
        };
    }
}

module.exports = User;
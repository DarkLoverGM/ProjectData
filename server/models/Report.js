class Reports {
    constructor(id, reportedUser, reporter, reason, detail, createdAt, status) {
        this.id = id;
        this.reportedUser = reportedUser;
        this.reporter = reporter;
        this.reason = reason;
        this.detail = detail;
        this.createdAt = createdAt;
        this.status = status;
    }
    static fromDB(row) {
        return new Reports(row);
    }
    toDB() {
        return {
            id: this.id,
            reportedUser: this.reportedUser,
            reporter: this.reporter,
            reason: this.reason,
            detail: this.detail,
            createdAt: this.createdAt,
            status: this.status
        };
    }
    toJSON() {
        return {
            id: this.id,
            reportedUser: this.reportedUser,
            reporter: this.reporter,
            reason: this.reason,
            detail: this.detail,
            createdAt: this.createdAt,
            status: this.status
        };
    }
}
module.exports = Reports;
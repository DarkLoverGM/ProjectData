const express = require('express');
const router = express.Router();

const videoCoreRoutes = require('./video/videoCoreController');
const videoReactionRoutes = require('./video/videoReactionController');
const videoCommentRoutes = require('./video/videoCommentController');
const videoLibraryRoutes = require('./video/videoLibraryController');
const videoSubtitleRoutes = require('./video/videoSubtitleController');

router.use('/', videoCoreRoutes);
router.use('/', videoReactionRoutes);
router.use('/', videoCommentRoutes);
router.use('/', videoLibraryRoutes);
router.use('/', videoSubtitleRoutes);

module.exports = router;
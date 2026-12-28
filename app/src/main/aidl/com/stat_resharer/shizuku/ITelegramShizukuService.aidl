package com.stat_resharer.shizuku;

import android.os.ParcelFileDescriptor;

interface ITelegramShizukuService {
    void destroy() = 16777114;
    List<String> listTelegramMedia() = 1;
    ParcelFileDescriptor openFileReadOnly(String path) = 2;
    List<String> listTelegramFolderSummaries() = 3;
    List<String> listTelegramFolderItems(String folderKey, boolean includeImages) = 4;
}

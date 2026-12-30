package com.biolog.biologserver.user.service;

import com.biolog.biologserver.accountdeletion.service.UserDeletionService;
import org.springframework.stereotype.Service;

@Service
public class UserDeactivationService {

    private final UserDeletionService userDeletionService;

    public UserDeactivationService(UserDeletionService userDeletionService) {
        this.userDeletionService = userDeletionService;
    }

    public void deactivate(Integer userId, String confirmationNickname) {
        userDeletionService.requestDeletion(userId, confirmationNickname);
    }
}

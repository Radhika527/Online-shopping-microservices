package com.shopping.order.client;

public interface UserClient {

    /**
     * Verifies that the customer exists in User Service.
     * Throws ResourceNotFoundException if the user does not exist,
     * or ExternalServiceException if User Service cannot be reached.
     */
    void verifyUserExists(Long userId);
}

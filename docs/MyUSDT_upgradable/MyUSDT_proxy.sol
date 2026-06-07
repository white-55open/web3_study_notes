// SPDX-License-Identifier: MIT
pragma solidity ^0.8.0;

contract Proxy {

    bytes32 private constant IMPLEMENTATION_SLOT =
    bytes32(uint256(keccak256("eip1967.proxy.implementation")) - 1);

    bytes32 private constant ADMIN_SLOT =
    bytes32(uint256(keccak256("eip1967.proxy.admin")) - 1);

    constructor(address _impl) {
        _setAdmin(msg.sender);
        _setImplementation(_impl);
    }

    modifier onlyAdmin() {
        require(msg.sender == admin(), "NOT_ADMIN");
        _;
    }

    function _setImplementation(address impl) internal {
        bytes32 slot = IMPLEMENTATION_SLOT;
        assembly {
            sstore(slot, impl)
        }
    }

    function _setAdmin(address a) internal {
        bytes32 slot = ADMIN_SLOT;
        assembly {
            sstore(slot, a)
        }
    }

    function implementation() public view returns (address rValue) {
        bytes32 slot = IMPLEMENTATION_SLOT;
        assembly {
            rValue := sload(slot)
        }
    }

    function admin() public view returns (address rValue) {
        bytes32 slot = ADMIN_SLOT;
        assembly {
            rValue := sload(slot)
        }
    }

    function changeAdmin(address newAdmin) external onlyAdmin {
        require(newAdmin != address(0), "ZERO_ADDR");
        _setAdmin(newAdmin);
    }

    function upgradeTo(address newImplementation)
    external onlyAdmin
    {
        require(msg.sender == admin());
        _setImplementation(newImplementation);
    }

    receive() external payable {
        _delegate();
    }

    fallback() external payable {
        _delegate();
    }

    function _delegate() internal {
        address impl = implementation();

        assembly {
            calldatacopy(0, 0, calldatasize())

            let result := delegatecall(gas(), impl, 0, calldatasize(), 0, 0)

            returndatacopy(0, 0, returndatasize())

            switch result
            case 0 {
                revert(0, returndatasize())
            }
            default {
                return (0, returndatasize())
            }
        }
    }
}

        .text
        .globl fact
fact:
        subu $sp, $sp, 16
        sw   $fp, 0($sp)
        sw   $ra, 4($sp)
        move $fp, $sp

        lw   $t0, 16($fp)
        bne  $t0, $zero, fact_recursive_case

        li   $v0, 1
        j    fact_exit

fact_recursive_case:
        sw   $t0, 8($fp)
        addiu $t1, $t0, -1
        subu $sp, $sp, 4
        sw   $t1, 0($sp)
        jal  fact
        addu $sp, $sp, 4

        lw   $t0, 8($fp)
        mult $t0, $v0
        mflo $v0

fact_exit:
        move $sp, $fp
        lw   $fp, 0($sp)
        lw   $ra, 4($sp)
        addu $sp, $sp, 16
        jr   $ra

        .globl main
main:
        subu $sp, $sp, 12
        sw   $fp, 0($sp)
        sw   $ra, 4($sp)
        move $fp, $sp

        li   $t0, 5
        subu $sp, $sp, 4
        sw   $t0, 0($sp)
        jal  fact
        addu $sp, $sp, 4

        subu $sp, $sp, 4
        sw   $v0, 0($sp)
        jal  output
        addu $sp, $sp, 4

        li   $v0, 0

        move $sp, $fp
        lw   $fp, 0($sp)
        lw   $ra, 4($sp)
        addu $sp, $sp, 12
        jr   $ra

        .globl output
output:
        subu $sp, $sp, 12
        sw   $fp, 0($sp)
        sw   $ra, 4($sp)
        sw   $a0, 8($sp)
        move $fp, $sp

        lw   $a0, 12($fp)
        li   $v0, 1
        syscall

        li   $a0, 10
        li   $v0, 11
        syscall

        li   $v0, 0

        lw   $a0, 8($fp)
        move $sp, $fp
        lw   $fp, 0($sp)
        lw   $ra, 4($sp)
        addu $sp, $sp, 12
        jr   $ra
